import fs from 'node:fs'
import path from 'node:path'

/**
 * Resolves frontend cloud settings with precedence:
 *   1. Process environment variables (e.g., Docker --build-arg)
 *   2. Vite .env* files (e.g., .env.production.local during deploy, .env.local for local dev)
 *   3. Repository root gitignored ../cloud.config.env
 */
export function resolveUiCloudEnv(viteEnv) {
  const configPath = path.resolve(process.cwd(), '..', 'cloud.config.env')
  const cloudConfig = {}

  if (fs.existsSync(configPath)) {
    for (const rawLine of fs.readFileSync(configPath, 'utf8').split(/\r?\n/)) {
      const line = rawLine.trim()
      if (!line || line.startsWith('#')) continue
      const idx = line.indexOf('=')
      if (idx <= 0) continue
      const key = line.slice(0, idx).trim()
      let val = line.slice(idx + 1).trim()
      if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
        val = val.slice(1, -1)
      }
      cloudConfig[key] = val
    }
  }

  return {
    apiBaseUrl: process.env.VITE_API_BASE_URL || viteEnv.VITE_API_BASE_URL || cloudConfig.API_BASE_URL || '',
    googleClientId: process.env.VITE_GOOGLE_CLIENT_ID || viteEnv.VITE_GOOGLE_CLIENT_ID || cloudConfig.GOOGLE_CLIENT_ID || '',
  }
}
