import { Injectable, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Amplify } from 'aws-amplify';
import { signIn, signOut, getCurrentUser, fetchAuthSession } from 'aws-amplify/auth';
import { environment } from '../../environments/environment';

export interface AWSAccount {
  accountId: string;
  accountName: string;
  role: string;
}

export interface AWSProfile {
  profileName: string;
  region: string;
  credentials?: any;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  // Signals for reactive state management
  isAuthenticated = signal<boolean>(false);
  currentUser = signal<any>(null);
  ssoError = signal<string | null>(null);
  selectedAccount = signal<AWSAccount | null>(null);
  selectedProfile = signal<AWSProfile | null>(null);

  constructor(private router: Router) {
    // Only configure Amplify if not using mock auth
    if (!environment.useMockAuth) {
      this.configureAmplify();
    } else {
      console.log('🔓 Running in mock authentication mode (no AWS Cognito required)');
    }
    this.checkAuthState();
  }

  private configureAmplify(): void {
    try {
      Amplify.configure({
        Auth: {
          Cognito: {
            userPoolId: environment.aws.userPoolId,
            userPoolClientId: environment.aws.userPoolWebClientId,
            identityPoolId: environment.aws.identityPoolId,
            loginWith: {
              oauth: {
                domain: environment.aws.oauth.domain,
                scopes: environment.aws.oauth.scope,
                redirectSignIn: [environment.aws.oauth.redirectSignIn],
                redirectSignOut: [environment.aws.oauth.redirectSignOut],
                responseType: environment.aws.oauth.responseType as 'code'
              }
            }
          }
        }
      });
      console.log('✅ AWS Amplify configured successfully');
    } catch (error) {
      console.error('❌ Error configuring Amplify:', error);
      this.ssoError.set('Failed to configure AWS SSO. Please check your configuration.');
    }
  }

  async checkAuthState(): Promise<void> {
    // Mock authentication mode
    if (environment.useMockAuth) {
      const mockAuthState = localStorage.getItem('mockAuth');
      if (mockAuthState === 'true') {
        this.currentUser.set({
          username: 'demo-user',
          userId: 'demo-123',
          attributes: {
            email: 'demo@example.com',
            name: 'Demo User'
          }
        });
        this.isAuthenticated.set(true);
        this.ssoError.set(null);
        console.log('✅ Mock user authenticated');
      } else {
        this.isAuthenticated.set(false);
        this.currentUser.set(null);
      }
      return;
    }

    // Real AWS Cognito authentication
    try {
      const user = await getCurrentUser();
      this.currentUser.set(user);
      this.isAuthenticated.set(true);
      this.ssoError.set(null);
      console.log('✅ User authenticated:', user);
    } catch (error) {
      console.log('ℹ️ User not authenticated');
      this.isAuthenticated.set(false);
      this.currentUser.set(null);
    }
  }

  async loginWithSSO(): Promise<void> {
    try {
      this.ssoError.set(null);

      // Mock authentication mode
      if (environment.useMockAuth) {
        console.log('🔓 Using mock authentication (bypassing AWS Cognito)');
        localStorage.setItem('mockAuth', 'true');
        this.currentUser.set({
          username: 'demo-user',
          userId: 'demo-123',
          attributes: {
            email: 'demo@example.com',
            name: 'Demo User'
          }
        });
        this.isAuthenticated.set(true);
        this.router.navigate(['/account-selection']);
        return;
      }

      // Check if Cognito is properly configured
      if (!environment.aws.userPoolId || environment.aws.userPoolId.includes('XXXX')) {
        this.ssoError.set(
          '❌ AWS Cognito is not configured. Please configure your User Pool ID, App Client ID, and OAuth domain in the environment file, or set useMockAuth to true for development.'
        );
        return;
      }

      // Initiate Cognito Hosted UI sign-in (SSO)
      await signIn({
        options: {
          authFlowType: 'USER_SRP_AUTH'
        }
      } as any);

      // After successful sign-in, check auth state
      await this.checkAuthState();

      if (this.isAuthenticated()) {
        this.router.navigate(['/account-selection']);
      }
    } catch (error: any) {
      console.error('❌ SSO Login error:', error);

      // Handle specific error cases
      if (error.code === 'UserNotFoundException') {
        this.ssoError.set('❌ User not found. Please check your credentials.');
      } else if (error.code === 'NotAuthorizedException') {
        this.ssoError.set('❌ Invalid credentials or user not authorized.');
      } else if (error.code === 'NetworkError') {
        this.ssoError.set('❌ Network error. Please check your internet connection and AWS configuration.');
      } else {
        this.ssoError.set(
          `❌ SSO Login Failed: ${error.message || 'Unable to connect to AWS Cognito. Please verify your configuration.'}`
        );
      }
    }
  }

  async logout(): Promise<void> {
    try {
      // Mock authentication mode
      if (environment.useMockAuth) {
        localStorage.removeItem('mockAuth');
        this.isAuthenticated.set(false);
        this.currentUser.set(null);
        this.selectedAccount.set(null);
        this.selectedProfile.set(null);
        this.router.navigate(['/login']);
        console.log('🔓 Mock user logged out');
        return;
      }

      // Real AWS Cognito logout
      await signOut();
      this.isAuthenticated.set(false);
      this.currentUser.set(null);
      this.selectedAccount.set(null);
      this.selectedProfile.set(null);
      this.router.navigate(['/login']);
    } catch (error) {
      console.error('Error logging out:', error);
    }
  }

  async getAwsCredentials(): Promise<any> {
    try {
      const session = await fetchAuthSession();
      return session.credentials;
    } catch (error) {
      console.error('Error fetching AWS credentials:', error);
      return null;
    }
  }

  selectAccount(account: AWSAccount): void {
    this.selectedAccount.set(account);
    console.log('Selected account:', account);
  }

  selectProfile(profile: AWSProfile): void {
    this.selectedProfile.set(profile);
    console.log('Selected profile:', profile);
  }

  clearSelection(): void {
    this.selectedAccount.set(null);
    this.selectedProfile.set(null);
  }

  /**
   * Fetch AWS accounts available to the authenticated user
   * In mock mode, returns predefined accounts from your AWS config
   * In production mode, fetches from AWS SSO/Organizations API
   */
  async fetchAvailableAccounts(): Promise<AWSAccount[]> {
    if (environment.useMockAuth) {
      // Return mock accounts based on your AWS SSO configuration
      return [
        { accountId: '780944133628', accountName: 'Integration (int_admin)', role: 'GTS-Admin' },
        { accountId: '350063297140', accountName: 'Development (dev_admin)', role: 'GTS-Admin-10H' },
        { accountId: '416721502314', accountName: 'ORT (ort_admin)', role: 'GTS-Admin' },
        { accountId: '886351739413', accountName: 'IAM (iam_admin)', role: 'GTS-Admin' },
        { accountId: '101000260731', accountName: 'DDM PowerUser (ddm_poweruser)', role: 'GTS-Admin' },
        { accountId: '297239069316', accountName: 'DDM1 (ddm1_admin)', role: 'GTS-Admin' },
        { accountId: '667742280175', accountName: 'DDM2 (ddm2_admin)', role: 'GTS-Admin' }
      ];
    }

    try {
      // In production, fetch from AWS Organizations or SSO API
      // This requires AWS SDK for Organizations
      const session = await fetchAuthSession();
      const credentials = session.credentials;

      if (!credentials) {
        throw new Error('No credentials available');
      }

      // TODO: Implement AWS Organizations listAccounts API call
      // For now, return empty array - implement when real SSO is configured
      console.log('✅ Would fetch accounts from AWS Organizations API');
      return [];
    } catch (error) {
      console.error('Error fetching AWS accounts:', error);
      return [];
    }
  }

  /**
   * Fetch AWS profiles available to the user
   * These correspond to AWS CLI profiles configured locally
   */
  async fetchAvailableProfiles(): Promise<AWSProfile[]> {
    if (environment.useMockAuth) {
      // Return profiles based on your AWS config
      return [
        { profileName: 'int_admin', region: 'us-west-2' },
        { profileName: 'dev_admin', region: 'us-west-2' },
        { profileName: 'ort_admin', region: 'us-west-2' },
        { profileName: 'iam_admin', region: 'us-west-2' },
        { profileName: 'ddm_poweruser', region: 'ap-south-1' },
        { profileName: 'ddm1_admin', region: 'ap-south-1' },
        { profileName: 'ddm2_admin', region: 'ap-south-1' },
        { profileName: 'default', region: 'us-west-2' }
      ];
    }

    try {
      // In production, could fetch from backend API or AWS Config
      // For now, return standard profiles
      return [
        { profileName: 'default', region: 'us-west-2' },
        { profileName: 'production', region: 'us-west-2' },
        { profileName: 'development', region: 'us-west-2' }
      ];
    } catch (error) {
      console.error('Error fetching AWS profiles:', error);
      return [];
    }
  }
}
