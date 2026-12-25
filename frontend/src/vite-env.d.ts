/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** API Gateway, e.g. http://localhost:8080. Every backend call goes through it. */
  readonly VITE_API_BASE_URL: string
  readonly VITE_GOOGLE_CLIENT_ID: string
  readonly VITE_PASSWORD_RESET_ENABLED?: string
  /** Public image CDN (MinIO locally), e.g. http://localhost:9000/pp-images */
  readonly VITE_CDN_BASE_URL: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
