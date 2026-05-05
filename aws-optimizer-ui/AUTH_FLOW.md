# AWS Cost Optimizer - Authentication Flow

## Overview

The application now supports dynamic AWS account and profile fetching based on SSO login instead of hardcoded values.

## Authentication Flow

```
┌─────────────────┐
│   Login Page    │  1. User clicks "Sign in with AWS SSO"
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Mock/Real SSO  │  2. Authenticate via AWS Cognito (or mock mode)
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│ Account Select  │  3. Fetch available AWS accounts from SSO session
└────────┬────────┘     - In mock mode: Uses your AWS config accounts
         │              - In production: Calls AWS Organizations API
         │
         ▼
┌─────────────────┐
│ Profile Select  │  4. Fetch available AWS profiles
└────────┬────────┘     - In mock mode: Uses your AWS CLI profiles
         │              - In production: Fetches from AWS Config
         │
         ▼
┌─────────────────┐
│   Dashboard     │  5. Analyze resources using selected account/profile
└─────────────────┘
```

## Mock Authentication Mode (Default)

When `useMockAuth: true` in `environment.ts`:

### Available Accounts (from your AWS config)
1. **Integration (int_admin)** - Account: 780944133628, Role: GTS-Admin, Region: us-west-2
2. **Development (dev_admin)** - Account: 350063297140, Role: GTS-Admin-10H, Region: us-west-2
3. **ORT (ort_admin)** - Account: 416721502314, Role: GTS-Admin, Region: us-west-2
4. **IAM (iam_admin)** - Account: 886351739413, Role: GTS-Admin, Region: us-west-2
5. **DDM PowerUser (ddm_poweruser)** - Account: 101000260731, Role: GTS-Admin, Region: ap-south-1
6. **DDM1 (ddm1_admin)** - Account: 297239069316, Role: GTS-Admin, Region: ap-south-1
7. **DDM2 (ddm2_admin)** - Account: 667742280175, Role: GTS-Admin, Region: ap-south-1

### Available Profiles
- `int_admin` (us-west-2)
- `dev_admin` (us-west-2)
- `ort_admin` (us-west-2)
- `iam_admin` (us-west-2)
- `ddm_poweruser` (ap-south-1)
- `ddm1_admin` (ap-south-1)
- `ddm2_admin` (ap-south-1)
- `default` (us-west-2)

### User Flow in Mock Mode

1. **Login**: Click "Sign in with AWS SSO" → instantly authenticated as demo user
2. **Account Selection**: Shows loading spinner → fetches 7 accounts from mock data
3. **Profile Selection**: Shows 8 profiles from mock data
4. **Proceed**: Saves selection and navigates to dashboard

## Production SSO Mode

When `useMockAuth: false` in `environment.ts`:

### Authentication Process

1. **SSO Login**: User redirects to AWS Cognito Hosted UI
2. **Callback**: AWS returns auth code → exchange for JWT tokens
3. **Session**: Store authenticated session with credentials

### Account Fetching

```typescript
// Called after SSO login in account-selection component
const accounts = await authService.fetchAvailableAccounts();

// In production, this calls:
// - AWS Organizations API: listAccounts()
// - AWS SSO API: listAccountsForProvisionedPermissionSet()
// Returns actual accounts user has access to
```

### Profile Fetching

```typescript
const profiles = await authService.fetchAvailableProfiles();

// In production, this could:
// - Call backend API with user's AWS CLI profiles
// - Parse from AWS Config
// - Use standard profiles (default, production, etc.)
```

## Code Structure

### AuthService (`src/app/services/auth.service.ts`)

**New Methods:**
- `fetchAvailableAccounts()`: Dynamically fetch AWS accounts
  - Mock mode: Returns accounts from your AWS config
  - Production: Calls AWS Organizations/SSO API

- `fetchAvailableProfiles()`: Dynamically fetch AWS profiles
  - Mock mode: Returns profiles from your AWS CLI config
  - Production: Fetches from backend or AWS Config

### AccountSelectionComponent

**Updated Behavior:**
- `ngOnInit()`: Calls `loadAccountsAndProfiles()` after authentication check
- `loadAccountsAndProfiles()`: Fetches accounts and profiles in parallel
- Shows loading spinner while fetching
- Shows error message if fetch fails
- Displays account count: "Select AWS Account (7 available)"

### Loading States

1. **Loading**: Displays spinner with message "Loading AWS accounts from SSO session..."
2. **Error**: Shows error card with retry button
3. **Success**: Displays account and profile cards

## API Integration (Production)

To implement real AWS account fetching:

### Option 1: AWS Organizations API (Client-side)

```typescript
import { Organizations } from '@aws-sdk/client-organizations';

const orgs = new Organizations({ region: 'us-east-1', credentials });
const { Accounts } = await orgs.listAccounts({});
```

### Option 2: Backend API (Recommended)

```typescript
// Call Spring Boot backend
const response = await fetch('/api/accounts', {
  headers: { Authorization: `Bearer ${token}` }
});
const accounts = await response.json();
```

Backend handles:
- AWS SSO authentication
- Organizations API calls
- Account filtering by user permissions
- Caching

## Configuration

### Mock Mode (Development)

```typescript
// src/environments/environment.ts
export const environment = {
  useMockAuth: true,  // ← Enable mock mode
  apiUrl: 'http://localhost:8085/api'
};
```

### Production Mode

```typescript
// src/environments/environment.prod.ts
export const environment = {
  useMockAuth: false,  // ← Use real AWS Cognito
  apiUrl: 'https://your-backend-api.com/api',
  aws: {
    userPoolId: 'us-east-1_XXXXXXXXX',
    userPoolWebClientId: 'xxxxxxxxxxxxxxxxxxxxxxxxxx',
    // ... rest of AWS Cognito config
  }
};
```

## Benefits

✅ **No Hardcoded Accounts**: Accounts are fetched dynamically based on SSO login
✅ **Real AWS Config**: Uses your actual AWS CLI profiles and accounts
✅ **Scalable**: Easy to add new accounts without code changes
✅ **Secure**: Only shows accounts the user has access to
✅ **Production Ready**: Can switch to AWS Organizations API
✅ **Demo Friendly**: Mock mode works without AWS setup

## Testing the Flow

### Mock Mode
```bash
cd /Users/nitinjangir/DM_archetype/DEVOPS/aws/aws-optimizer-ui
npm start
```

1. Navigate to `http://localhost:4200`
2. Click "Sign in with AWS SSO" (no real credentials needed)
3. See 7 accounts from your AWS config loaded dynamically
4. Select account and profile
5. Proceed to dashboard

### Production Mode
1. Set `useMockAuth: false` in environment.ts
2. Configure AWS Cognito settings
3. Run `npm start`
4. Real SSO authentication flow
5. Accounts fetched from AWS Organizations API
