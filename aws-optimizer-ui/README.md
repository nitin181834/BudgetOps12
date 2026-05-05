# AWS Cost Optimizer - Angular Frontend

Modern Angular application for visualizing AWS cost optimization recommendations with flexible authentication.

## Features

- **Mock Authentication Mode**: Demo mode for quick development (no AWS Cognito required)
- **AWS SSO Authentication**: Production-ready login using AWS Cognito (optional)
- **Account Selection**: Choose AWS account and profile to analyze
- **Interactive Dashboard**: View cost analysis and optimization recommendations
- **Real-time Data**: Live updates from Spring Boot backend
- **Modern UI**: Beautiful, responsive interface with animations

## Prerequisites

- Node.js 18+ and npm
- Spring Boot backend running at http://localhost:8080
- AWS Cognito User Pool (only if using real SSO authentication)

## Quick Start (Demo Mode)

### 1. Install Dependencies

```bash
npm install
```

### 2. Start Development Server

```bash
npm start
```

The application will be available at `http://localhost:4200`

**Note**: By default, the app runs in **demo mode** with mock authentication enabled. No AWS Cognito configuration needed! Just click "Sign in with AWS SSO" to proceed.

## Production Setup (Real AWS SSO)

### 1. Disable Mock Authentication

Edit `src/environments/environment.ts` and set `useMockAuth` to `false`:

```typescript
export const environment = {
  production: false,
  apiUrl: 'http://localhost:8080/api',

  // Set to false to use real AWS Cognito SSO
  useMockAuth: false,

  aws: {
    region: 'us-east-1',
    userPoolId: 'YOUR_USER_POOL_ID',
    userPoolWebClientId: 'YOUR_CLIENT_ID',
    identityPoolId: 'YOUR_IDENTITY_POOL_ID',
    oauth: {
      domain: 'your-domain.auth.us-east-1.amazoncognito.com',
      scope: ['openid', 'email', 'profile', 'aws.cognito.signin.user.admin'],
      redirectSignIn: 'http://localhost:4200/',
      redirectSignOut: 'http://localhost:4200/',
      responseType: 'code'
    }
  }
};
```

### 2. Configure AWS Cognito

Follow the [AWS Cognito Setup Guide](#aws-cognito-setup-guide) below.

## Project Structure

```
src/
├── app/
│   ├── components/
│   │   ├── login/                    # SSO login page
│   │   ├── account-selection/        # Account/profile selection
│   │   └── dashboard/                # Main dashboard
│   ├── services/
│   │   ├── auth.service.ts           # AWS Cognito authentication
│   │   └── aws-optimizer.service.ts  # Backend API communication
│   ├── app.routes.ts                 # Application routing
│   └── app.config.ts                 # Application configuration
└── environments/
    ├── environment.ts                # Development environment
    └── environment.prod.ts           # Production environment
```

## User Flow

1. **Login Page** (`/login`)
   - Click "Sign in with AWS SSO"
   - Redirects to AWS Cognito hosted UI
   - Handles authentication and errors

2. **Account Selection** (`/account-selection`)
   - Select AWS account (Production, Development, Staging, Test)
   - Select AWS profile (default, production, development, staging)
   - Click "Proceed to Dashboard"

3. **Dashboard** (`/dashboard`)
   - View cost analysis summary
   - See resource breakdown by type (EC2, RDS, S3, etc.)
   - Review optimization recommendations
   - View potential savings

## API Integration

The frontend communicates with the Spring Boot backend:

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/resources/analyze` | GET | Analyze AWS resources |
| `/api/recommendations` | GET | Get optimization recommendations |
| `/api/what-if/simulate` | POST | Simulate optimization scenarios |
| `/api/optimize/execute` | POST | Execute optimizations |

## Building for Production

```bash
npm run build
```

Build output will be in `dist/aws-optimizer-ui/`

## Environment Variables

For production, update `src/environments/environment.prod.ts`:

```typescript
export const environment = {
  production: true,
  apiUrl: 'https://your-backend-api.com/api',
  aws: {
    // Production AWS Cognito configuration
  }
};
```

## AWS Cognito Setup Guide

1. **Create User Pool**:
   - Go to AWS Cognito console
   - Create new User Pool
   - Configure sign-in options (email, username)
   - Add app client (SPA type)

2. **Configure App Client**:
   - Enable "Authorization code grant" flow
   - Add callback URL: `http://localhost:4200/`
   - Add sign-out URL: `http://localhost:4200/`
   - Enable OAuth scopes: `openid`, `email`, `profile`

3. **Create Identity Pool**:
   - Link to User Pool
   - Configure unauthenticated access (optional)
   - Note down the Identity Pool ID

4. **Update environment.ts** with your configuration values

## Troubleshooting

### SSO Login Fails

- Verify User Pool ID and Client ID are correct
- Check OAuth configuration (callback URLs, scopes)
- Ensure AWS Cognito domain is properly configured
- Check browser console for detailed error messages

### Backend Connection Fails

- Ensure Spring Boot backend is running on port 8080
- Check CORS configuration in backend
- Verify API URL in environment configuration
- Check browser network tab for failed requests

### Build Errors

```bash
# Clear node_modules and reinstall
rm -rf node_modules package-lock.json
npm install

# Clear Angular cache
rm -rf .angular
```

## Technology Stack

- **Angular**: 20.3.4 (standalone components)
- **AWS Amplify**: 6.9.3 (Cognito authentication)
- **RxJS**: 7.8.1 (reactive programming)
- **TypeScript**: 5.9.3

## Development

```bash
npm start          # Start dev server
npm run build      # Production build
npm test           # Run tests
npm run lint       # Lint code
```

## Contributing

1. Follow Angular style guide
2. Use TypeScript strict mode
3. Implement proper error handling
4. Write unit tests for services
5. Use reactive patterns (RxJS)

## Additional Resources

For more information on using the Angular CLI, visit the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.
