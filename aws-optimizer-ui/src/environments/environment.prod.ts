export const environment = {
  production: true,
  apiUrl: 'https://your-api-domain.com/api',

  // AWS Cognito Configuration
  aws: {
    region: 'us-east-1',
    userPoolId: 'us-east-1_XXXXXXXXX',
    userPoolWebClientId: 'xxxxxxxxxxxxxxxxxxxxxxxxxx',
    identityPoolId: 'us-east-1:xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx',

    oauth: {
      domain: 'your-domain.auth.us-east-1.amazoncognito.com',
      scope: ['openid', 'email', 'profile', 'aws.cognito.signin.user.admin'],
      redirectSignIn: 'https://your-domain.com/',
      redirectSignOut: 'https://your-domain.com/',
      responseType: 'code'
    }
  }
};
