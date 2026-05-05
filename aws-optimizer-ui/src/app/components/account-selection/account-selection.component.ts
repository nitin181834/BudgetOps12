import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService, AWSAccount, AWSProfile } from '../../services/auth.service';

@Component({
  selector: 'app-account-selection',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './account-selection.component.html',
  styleUrls: ['./account-selection.component.scss']
})
export class AccountSelectionComponent implements OnInit {
  // Dynamically fetched AWS accounts (from SSO/Organizations API)
  availableAccounts: AWSAccount[] = [];

  // Dynamically fetched AWS profiles (from AWS Config)
  availableProfiles: AWSProfile[] = [];

  selectedAccount: AWSAccount | null = null;
  selectedProfile: AWSProfile | null = null;
  isLoading = true;
  isProceeding = false;
  errorMessage: string | null = null;

  constructor(
    public authService: AuthService,
    private router: Router
  ) {}

  async ngOnInit(): Promise<void> {
    // Check if user is authenticated
    if (!this.authService.isAuthenticated()) {
      this.router.navigate(['/login']);
      return;
    }

    // Fetch available accounts and profiles from AWS after SSO login
    await this.loadAccountsAndProfiles();

    // Load previously selected account/profile if available
    this.selectedAccount = this.authService.selectedAccount();
    this.selectedProfile = this.authService.selectedProfile();
  }

  async loadAccountsAndProfiles(): Promise<void> {
    this.isLoading = true;
    this.errorMessage = null;

    try {
      console.log('📋 Fetching AWS accounts and profiles from SSO session...');

      // Fetch accounts and profiles in parallel
      const [accounts, profiles] = await Promise.all([
        this.authService.fetchAvailableAccounts(),
        this.authService.fetchAvailableProfiles()
      ]);

      this.availableAccounts = accounts;
      this.availableProfiles = profiles;

      console.log(`✅ Loaded ${accounts.length} accounts and ${profiles.length} profiles`);

      if (accounts.length === 0) {
        this.errorMessage = 'No AWS accounts found. Please check your SSO configuration.';
      }
    } catch (error) {
      console.error('❌ Error loading accounts/profiles:', error);
      this.errorMessage = 'Failed to load AWS accounts. Please try logging in again.';
    } finally {
      this.isLoading = false;
    }
  }

  selectAccount(account: AWSAccount): void {
    this.selectedAccount = account;
  }

  selectProfile(profile: AWSProfile): void {
    this.selectedProfile = profile;
  }

  async proceed(): Promise<void> {
    if (!this.selectedAccount || !this.selectedProfile) {
      alert('Please select both an account and a profile');
      return;
    }

    this.isProceeding = true;

    try {
      // Save selections
      this.authService.selectAccount(this.selectedAccount);
      this.authService.selectProfile(this.selectedProfile);

      console.log('✅ Selected account:', this.selectedAccount.accountName);
      console.log('✅ Selected profile:', this.selectedProfile.profileName);

      // In production, you would:
      // 1. Call AWS STS AssumeRole with the selected account and role
      // 2. Store temporary credentials
      // 3. Use these credentials for subsequent AWS API calls

      // Navigate to dashboard
      this.router.navigate(['/dashboard']);
    } catch (error) {
      console.error('❌ Error during account selection:', error);
      this.errorMessage = 'Failed to assume role. Please try again.';
      this.isProceeding = false;
    }
  }

  retry(): void {
    this.loadAccountsAndProfiles();
  }

  logout(): void {
    this.authService.logout();
  }
}
