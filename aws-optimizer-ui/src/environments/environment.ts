export const environment = {
  production: false,
  apiUrl: 'http://localhost:8085/api',

  // Development mode: Set to true to bypass AWS Cognito authentication for demo purposes
  // Set to false to use real AWS Cognito SSO
  useMockAuth: true,

  // AWS Cognito Configuration
  // Only needed if useMockAuth is false
  aws: {
    region: 'us-east-1',
    userPoolId: 'us-east-1_XXXXXXXXX', // Replace with your Cognito User Pool ID
    userPoolWebClientId: 'xxxxxxxxxxxxxxxxxxxxxxxxxx', // Replace with your App Client ID
    identityPoolId: 'us-east-1:xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx', // Replace with your Identity Pool ID

    // OAuth configuration for SSO
    oauth: {
      domain: 'your-domain.auth.us-east-1.amazoncognito.com', // Replace with your Cognito domain
      scope: ['openid', 'email', 'profile', 'aws.cognito.signin.user.admin'],
      redirectSignIn: 'http://localhost:4200/',
      redirectSignOut: 'http://localhost:4200/',
      responseType: 'code'
    }
  }
};
