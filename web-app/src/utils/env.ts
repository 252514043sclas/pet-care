export const env = {
  appName: import.meta.env.VITE_APP_NAME || 'PetCare',
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL || 'http://localhost/petcare/public/api').replace(/\/+$/, ''),
  assetBaseUrl: (import.meta.env.VITE_ASSET_BASE_URL || 'http://localhost/petcare/public').replace(/\/+$/, ''),
} as const
