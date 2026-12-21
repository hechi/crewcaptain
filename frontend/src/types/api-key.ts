export interface ApiKey {
  id: string;
  name: string;
  /** First 8 characters of the key, for recognising it. Never the full key. */
  prefix: string;
  scopes: string[];
  expiresAt: string;
  lastUsedAt: string | null;
  createdAt: string;
  revokedAt: string | null;
}

export interface CreateApiKeyRequest {
  name: string;
  expiresInDays?: number;
}

/** The only response that ever contains the plaintext key. */
export interface CreatedApiKey {
  id: string;
  name: string;
  prefix: string;
  scopes: string[];
  expiresAt: string;
  createdAt: string;
  key: string;
}
