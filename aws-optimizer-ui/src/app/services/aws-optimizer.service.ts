import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface Resource {
  resourceId: string;
  resourceType: string;
  name: string;
  region: string;
  state: string;
  monthlyCost: number;
  cpuUtilization?: number;
  memoryUtilization?: number;
  tags: { [key: string]: string };
}

export interface Recommendation {
  recommendationId: string;
  resourceId: string;
  title: string;
  description: string;
  optimizationType: string;
  currentConfiguration: string;
  recommendedConfiguration: string;
  monthlySavings: number;
  annualSavings: number;
  priority: string;
  confidenceScore: ConfidenceScore;
  riskLevel: string;
  complexity: string;
}

export interface ConfidenceScore {
  overallScore: number;
  dataQualityScore: number;
  patternConsistencyScore: number;
  costImpactScore: number;
  riskAssessmentScore: number;
  businessImpactScore: number;
  confidenceLevel: string;
}

export interface AnalysisResponse {
  success: boolean;
  totalResources: number;
  resources: Resource[];
  summary: {
    totalMonthlyCost: number;
    totalAnnualCost: number;
    idleResources: number;
    underutilizedResources: number;
    byType: { [key: string]: number };
    byRegion: { [key: string]: number };
  };
}

export interface RecommendationResponse {
  success: boolean;
  totalRecommendations: number;
  recommendations: Recommendation[];
  summary: {
    totalMonthlySavings: number;
    totalAnnualSavings: number;
    averageConfidence: number;
    byPriority: { [key: string]: number };
    byType: { [key: string]: number };
  };
}

@Injectable({
  providedIn: 'root'
})
export class AwsOptimizerService {
  private apiUrl = environment.apiUrl;

  constructor(private http: HttpClient) {}

  private getHeaders(profile?: string, region?: string): HttpHeaders {
    let headers = new HttpHeaders({
      'Content-Type': 'application/json'
    });

    // Add AWS profile and region headers if provided
    if (profile) {
      headers = headers.set('X-AWS-Profile', profile);
    }
    if (region) {
      headers = headers.set('X-AWS-Region', region);
    }

    return headers;
  }

  // Health check
  healthCheck(): Observable<any> {
    return this.http.get(`${this.apiUrl}/resources/health`);
  }

  // Analyze all AWS resources with profile and region
  analyzeResources(profile: string, region: string): Observable<AnalysisResponse> {
    return this.http.get<AnalysisResponse>(`${this.apiUrl}/resources/analyze`, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Analyze specific resource type with profile and region
  analyzeResourceType(type: string, profile: string, region: string): Observable<AnalysisResponse> {
    return this.http.get<AnalysisResponse>(`${this.apiUrl}/resources/${type}`, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Get all recommendations with profile and region
  getRecommendations(profile: string, region: string): Observable<RecommendationResponse> {
    return this.http.get<RecommendationResponse>(`${this.apiUrl}/recommendations`, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Get high priority recommendations with profile and region
  getHighPriorityRecommendations(profile: string, region: string): Observable<Recommendation[]> {
    return this.http.get<Recommendation[]>(`${this.apiUrl}/recommendations/high-priority`, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Get quick wins with profile and region
  getQuickWins(profile: string, region: string): Observable<Recommendation[]> {
    return this.http.get<Recommendation[]>(`${this.apiUrl}/recommendations/quick-wins`, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Simulate what-if scenario
  simulateScenario(resources: Resource[], recommendations: Recommendation[]): Observable<any> {
    return this.http.post(`${this.apiUrl}/what-if/simulate`, {
      resources,
      recommendations
    }, { headers: this.getHeaders() });
  }

  // Simulate a single recommendation with profile and region
  simulateRecommendation(recommendationId: string, profile: string, region: string): Observable<any> {
    return this.http.post(`${this.apiUrl}/recommendations/${recommendationId}/simulate`, {}, {
      headers: this.getHeaders(profile, region)
    });
  }

  // Execute optimization
  executeOptimization(recommendation: Recommendation, isDryRun: boolean = true, executedBy: string = 'user'): Observable<any> {
    return this.http.post(`${this.apiUrl}/optimize/execute`, {
      recommendation,
      isDryRun,
      executedBy
    }, { headers: this.getHeaders() });
  }

  // Get optimization history
  getOptimizationHistory(days?: number): Observable<any> {
    const params = days ? `?days=${days}` : '';
    return this.http.get(`${this.apiUrl}/optimize/history${params}`);
  }

  // Get specific execution
  getExecution(executionId: string): Observable<any> {
    return this.http.get(`${this.apiUrl}/optimize/history/${executionId}`);
  }
}
