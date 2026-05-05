import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { AwsOptimizerService, AnalysisResponse, RecommendationResponse } from '../../services/aws-optimizer.service';
import { ModalComponent } from '../modal/modal.component';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, ModalComponent],
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.scss']
})
export class DashboardComponent implements OnInit {
  isLoading = false;
  analysisData: AnalysisResponse | null = null;
  recommendationsData: RecommendationResponse | null = null;
  errorMessage: string | null = null;

  // Modal states
  isDetailsModalOpen = false;
  isSimulateModalOpen = false;
  selectedRecommendation: any = null;
  simulationResult: any = null;
  isSimulating = false;

  constructor(
    public authService: AuthService,
    private router: Router,
    private optimizerService: AwsOptimizerService
  ) {}

  ngOnInit(): void {
    // Check authentication and account selection
    if (!this.authService.isAuthenticated()) {
      this.router.navigate(['/login']);
      return;
    }

    if (!this.authService.selectedAccount() || !this.authService.selectedProfile()) {
      this.router.navigate(['/account-selection']);
      return;
    }

    // Load initial data
    this.loadDashboardData();
  }

  async loadDashboardData(): Promise<void> {
    this.isLoading = true;
    this.errorMessage = null;

    // Extract profile and region from AuthService
    const selectedProfile = this.authService.selectedProfile();
    const profile = selectedProfile?.profileName;
    const region = selectedProfile?.region;

    if (!profile || !region) {
      console.error('❌ Profile or region not selected');
      this.errorMessage = 'Please select an AWS profile and region';
      this.isLoading = false;
      return;
    }

    console.log(`🔍 Loading dashboard data with profile: ${profile}, region: ${region}`);

    try {
      // Analyze resources with selected profile and region
      this.optimizerService.analyzeResources(profile, region).subscribe({
        next: (data) => {
          this.analysisData = data;
          console.log('✅ Analysis data loaded:', data);
        },
        error: (error) => {
          console.error('❌ Error loading analysis:', error);
          this.errorMessage = 'Failed to load resource analysis. Backend may not be running.';
        }
      });

      // Get recommendations with selected profile and region
      this.optimizerService.getRecommendations(profile, region).subscribe({
        next: (data) => {
          this.recommendationsData = data;
          console.log('✅ Recommendations loaded:', data);
          this.isLoading = false;
        },
        error: (error) => {
          console.error('❌ Error loading recommendations:', error);
          this.isLoading = false;
        }
      });
    } catch (error) {
      console.error('❌ Error loading dashboard data:', error);
      this.errorMessage = 'Failed to load dashboard data';
      this.isLoading = false;
    }
  }

  changeAccount(): void {
    this.authService.clearSelection();
    this.router.navigate(['/account-selection']);
  }

  logout(): void {
    this.authService.logout();
  }

  formatCurrency(value: number | undefined): string {
    if (!value) return '$0.00';
    return new Intl.NumberFormat('en-US', {
      style: 'currency',
      currency: 'USD'
    }).format(value);
  }

  formatNumber(value: number | undefined): string {
    if (!value) return '0';
    return new Intl.NumberFormat('en-US').format(value);
  }

  // Computed properties for template
  get totalMonthlyCost(): number {
    return this.analysisData?.summary?.totalMonthlyCost || 0;
  }

  get potentialSavings(): number {
    return this.recommendationsData?.summary?.totalMonthlySavings || 0;
  }

  get savingsPercentage(): number {
    if (this.totalMonthlyCost === 0) return 0;
    return (this.potentialSavings / this.totalMonthlyCost) * 100;
  }

  get totalResourcesAnalyzed(): number {
    return this.analysisData?.totalResources || 0;
  }

  get resourceBreakdown(): Array<{ resourceType: string; count: number; currentCost: number; potentialSavings: number }> {
    if (!this.analysisData?.summary?.byType) return [];

    return Object.entries(this.analysisData.summary.byType).map(([type, count]) => ({
      resourceType: type,
      count: count as number,
      currentCost: 0, // This would need to be calculated from resources
      potentialSavings: 0 // This would need to be calculated from recommendations
    }));
  }

  get recommendations(): Array<any> {
    return this.recommendationsData?.recommendations || [];
  }

  getConfidenceScore(recommendation: any): number {
    return recommendation.confidenceScore?.overallScore || 0;
  }

  retry(): void {
    this.loadDashboardData();
  }

  viewDetails(recommendation: any): void {
    console.log('📋 View Details clicked for:', recommendation);
    this.selectedRecommendation = recommendation;
    this.isDetailsModalOpen = true;
  }

  closeDetailsModal(): void {
    this.isDetailsModalOpen = false;
    this.selectedRecommendation = null;
  }

  simulate(recommendation: any): void {
    console.log('🔬 Simulate clicked for:', recommendation);

    // Extract profile and region
    const selectedProfile = this.authService.selectedProfile();
    const profile = selectedProfile?.profileName;
    const region = selectedProfile?.region;

    if (!profile || !region) {
      this.errorMessage = 'Error: Profile or region not selected';
      return;
    }

    this.selectedRecommendation = recommendation;
    this.isSimulateModalOpen = true;
    this.isSimulating = true;
    this.simulationResult = null;

    // Call simulation API
    this.optimizerService.simulateRecommendation(
      recommendation.recommendationId,
      profile,
      region
    ).subscribe({
      next: (result) => {
        console.log('✅ Simulation result:', result);
        this.simulationResult = result;
        this.isSimulating = false;
      },
      error: (error) => {
        console.error('❌ Simulation failed:', error);
        this.simulationResult = {
          success: false,
          error: error.message || 'Unknown error occurred'
        };
        this.isSimulating = false;
      }
    });
  }

  closeSimulateModal(): void {
    this.isSimulateModalOpen = false;
    this.selectedRecommendation = null;
    this.simulationResult = null;
    this.isSimulating = false;
  }
}
