'use client';

import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { createApiKey, listApiKeys, revokeApiKey } from '@/lib/api-client';
import { useStableToken } from '@/lib/useStableToken';
import { ApiKey, CreatedApiKey } from '@/types/api-key';

const MAX_ACTIVE_KEYS = 10;
const EXPIRING_SOON_DAYS = 14;
const DAY_MS = 24 * 60 * 60 * 1000;

const EXPIRY_OPTIONS = [
  { days: 30, label: '30 days' },
  { days: 90, label: '90 days (default)' },
  { days: 180, label: '180 days' },
  { days: 365, label: '365 days (maximum)' },
];

type KeyState = 'active' | 'expiring' | 'expired' | 'revoked';

function keyState(key: ApiKey, now: number): KeyState {
  if (key.revokedAt) return 'revoked';
  const expires = new Date(key.expiresAt).getTime();
  if (expires <= now) return 'expired';
  if (expires - now <= EXPIRING_SOON_DAYS * DAY_MS) return 'expiring';
  return 'active';
}

function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

function errorMessage(err: unknown, fallback: string): string {
  return err instanceof Error && err.message ? err.message : fallback;
}

const inputStyle: React.CSSProperties = {
  padding: '8px 12px',
  borderRadius: 'var(--radius-medium)',
  border: '1px solid var(--color-border)',
  backgroundColor: 'var(--color-bg-elevated)',
  color: 'var(--color-text-primary)',
  fontSize: 'var(--text-body)',
  fontFamily: 'var(--font-ui)',
  boxSizing: 'border-box',
};

const primaryButton: React.CSSProperties = {
  padding: '8px 16px',
  borderRadius: 'var(--radius-medium)',
  border: '1px solid var(--color-border-glow)',
  backgroundColor: 'var(--color-primary-muted)',
  color: 'var(--color-primary)',
  cursor: 'pointer',
  fontWeight: 'var(--weight-semibold)',
  fontSize: 'var(--text-body)',
};

const secondaryButton: React.CSSProperties = {
  padding: '6px 12px',
  borderRadius: 'var(--radius-medium)',
  border: '1px solid var(--color-border)',
  backgroundColor: 'transparent',
  color: 'var(--color-text-secondary)',
  cursor: 'pointer',
  fontSize: 'var(--text-small)',
};

const dangerButton: React.CSSProperties = {
  ...secondaryButton,
  border: '1px solid var(--color-alert)',
  color: 'var(--color-alert)',
};

const BADGES: Record<Exclude<KeyState, 'active'>, { label: string; color: string; background: string }> = {
  expiring: { label: '⚠ Expires soon', color: 'var(--color-warning)', background: 'var(--color-warning-muted)' },
  expired: { label: 'Expired', color: 'var(--color-alert)', background: 'var(--color-alert-muted)' },
  revoked: { label: 'Revoked', color: 'var(--color-text-secondary)', background: 'var(--color-bg-elevated)' },
};

export default function ApiKeysSection() {
  const { getToken, isAuthenticated } = useStableToken();
  const [keys, setKeys] = useState<ApiKey[] | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [name, setName] = useState('');
  const [expiresInDays, setExpiresInDays] = useState(90);
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  const [createdKey, setCreatedKey] = useState<CreatedApiKey | null>(null);
  const [confirmRevokeId, setConfirmRevokeId] = useState<string | null>(null);
  const [revokingId, setRevokingId] = useState<string | null>(null);
  const [revokeError, setRevokeError] = useState<string | null>(null);

  const nameId = useId();
  const expiryId = useId();
  const nameInputRef = useRef<HTMLInputElement>(null); // focus returns here: the submit button is disabled once the form is cleared

  const fetchKeys = useCallback(async () => {
    const token = getToken();
    if (!isAuthenticated || !token) return;
    setLoading(true);
    setLoadError(null);
    try {
      setKeys(await listApiKeys(token));
    } catch (err) {
      setLoadError(errorMessage(err, 'Failed to load API keys'));
    } finally {
      setLoading(false);
    }
  }, [getToken, isAuthenticated]);

  useEffect(() => {
    fetchKeys();
  }, [fetchKeys]);

  const now = Date.now();
  const activeCount = (keys ?? []).filter((k) => {
    const s = keyState(k, now);
    return s === 'active' || s === 'expiring';
  }).length;
  const limitReached = activeCount >= MAX_ACTIVE_KEYS;

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    const token = getToken();
    if (!token || !name.trim() || creating) return;
    setCreating(true);
    setCreateError(null);
    try {
      const created = await createApiKey(token, { name: name.trim(), expiresInDays });
      setCreatedKey(created);
      setName('');
      setExpiresInDays(90);
      await fetchKeys();
    } catch (err) {
      setCreateError(errorMessage(err, 'Failed to create API key'));
    } finally {
      setCreating(false);
    }
  }

  async function handleRevoke(id: string) {
    const token = getToken();
    if (!token) return;
    setRevokingId(id);
    setRevokeError(null);
    try {
      await revokeApiKey(token, id);
      setConfirmRevokeId(null);
      await fetchKeys();
    } catch (err) {
      setRevokeError(errorMessage(err, 'Failed to revoke API key'));
    } finally {
      setRevokingId(null);
    }
  }

  function closeKeyDialog() {
    setCreatedKey(null); // the plaintext key is dropped from memory here
  }

  return (
    <section
      data-testid="settings-section-api-keys"
      aria-labelledby="api-keys-heading"
      style={{
        marginBottom: 'var(--space-6)',
        padding: 'var(--space-5)',
        borderRadius: 'var(--radius-large)',
        border: '1px solid var(--color-border)',
        backgroundColor: 'var(--color-bg-surface)',
      }}
    >
      <h2
        id="api-keys-heading"
        style={{
          fontSize: 'var(--text-h3)',
          fontFamily: 'var(--font-heading)',
          fontWeight: 'var(--weight-semibold)',
          color: 'var(--color-text-primary)',
          margin: '0 0 var(--space-2) 0',
        }}
      >
        API keys
      </h2>
      <p style={{ margin: '0 0 var(--space-4) 0', color: 'var(--color-text-secondary)', fontSize: 'var(--text-small)' }}>
        Let another app (for example CrewCaptain Notes) read your people directory: name, email and
        last-changed date. A key is read-only, works on that one endpoint only, expires, and can be revoked at any
        time. Use it over HTTPS and keep it secret.
      </p>

      <form
        onSubmit={handleCreate}
        data-testid="api-key-form"
        style={{ display: 'flex', gap: 'var(--space-3)', flexWrap: 'wrap', alignItems: 'flex-end', marginBottom: 'var(--space-4)' }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px', flex: '1 1 200px' }}>
          <label htmlFor={nameId} style={{ fontSize: 'var(--text-small)', color: 'var(--color-text-secondary)' }}>
            Name
          </label>
          <input
            id={nameId}
            ref={nameInputRef}
            data-testid="api-key-name-input"
            type="text"
            value={name}
            maxLength={100}
            required
            placeholder="e.g. Captain's Log sync"
            onChange={(e) => setName(e.target.value)}
            style={inputStyle}
          />
        </div>
        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
          <label htmlFor={expiryId} style={{ fontSize: 'var(--text-small)', color: 'var(--color-text-secondary)' }}>
            Expires after
          </label>
          <select
            id={expiryId}
            data-testid="api-key-expiry-select"
            value={expiresInDays}
            onChange={(e) => setExpiresInDays(Number(e.target.value))}
            style={inputStyle}
          >
            {EXPIRY_OPTIONS.map((o) => (
              <option key={o.days} value={o.days}>
                {o.label}
              </option>
            ))}
          </select>
        </div>
        <button
          type="submit"
          data-testid="api-key-create-btn"
          disabled={creating || !name.trim() || limitReached}
          style={{ ...primaryButton, opacity: creating || !name.trim() || limitReached ? 0.6 : 1 }}
        >
          {creating ? 'Creating…' : 'Create key'}
        </button>
      </form>

      {limitReached && (
        <p data-testid="api-key-limit-note" style={{ margin: '0 0 var(--space-3) 0', color: 'var(--color-warning)', fontSize: 'var(--text-small)' }}>
          You have {MAX_ACTIVE_KEYS} active keys, the maximum. Revoke one to create another.
        </p>
      )}

      {createError && (
        <div
          role="alert"
          data-testid="api-key-create-error"
          style={{ margin: '0 0 var(--space-3) 0', color: 'var(--color-alert)', fontSize: 'var(--text-body)' }}
        >
          {createError}
        </div>
      )}
      {revokeError && (
        <div
          role="alert"
          data-testid="api-key-revoke-error"
          style={{ margin: '0 0 var(--space-3) 0', color: 'var(--color-alert)', fontSize: 'var(--text-body)' }}
        >
          {revokeError}
        </div>
      )}

      {loading && keys === null ? (
        <p role="status" data-testid="api-keys-loading" style={{ color: 'var(--color-text-secondary)' }}>
          Loading API keys…
        </p>
      ) : loadError ? (
        <div role="alert" data-testid="api-keys-error" style={{ color: 'var(--color-alert)' }}>
          <p style={{ margin: '0 0 var(--space-2) 0' }}>{loadError}</p>
          <button type="button" data-testid="api-keys-retry-btn" onClick={fetchKeys} style={secondaryButton}>
            Retry
          </button>
        </div>
      ) : keys && keys.length === 0 ? (
        <p data-testid="api-keys-empty" style={{ color: 'var(--color-text-secondary)', margin: 0 }}>
          No API keys yet. Create one above to connect another app.
        </p>
      ) : (
        <ul data-testid="api-keys-list" aria-label="API keys" style={{ listStyle: 'none', margin: 0, padding: 0, display: 'grid', gap: 'var(--space-3)' }}>
          {(keys ?? []).map((key) => {
            const state = keyState(key, now);
            const badge = state === 'active' ? null : BADGES[state];
            const canRevoke = state !== 'revoked';
            const confirming = confirmRevokeId === key.id;
            return (
              <li
                key={key.id}
                data-testid={`api-key-row-${key.id}`}
                style={{
                  padding: 'var(--space-3) var(--space-4)',
                  borderRadius: 'var(--radius-medium)',
                  border: `1px solid ${state === 'expiring' ? 'var(--color-warning)' : 'var(--color-border)'}`,
                  backgroundColor: 'var(--color-bg-elevated)',
                  opacity: state === 'revoked' || state === 'expired' ? 0.75 : 1,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: 'var(--space-3)', flexWrap: 'wrap', alignItems: 'center' }}>
                  <div>
                    <strong style={{ color: 'var(--color-text-primary)' }}>{key.name}</strong>{' '}
                    <code style={{ fontFamily: 'var(--font-mono)', color: 'var(--color-text-secondary)' }}>{key.prefix}…</code>{' '}
                    {badge && (
                      <span
                        data-testid={`api-key-badge-${key.id}`}
                        style={{
                          marginLeft: 'var(--space-2)',
                          padding: '2px 8px',
                          borderRadius: 'var(--radius-full)',
                          fontSize: 'var(--text-caption)',
                          fontFamily: 'var(--font-mono)',
                          color: badge.color,
                          backgroundColor: badge.background,
                        }}
                      >
                        {badge.label}
                      </span>
                    )}
                  </div>
                  {canRevoke &&
                    (confirming ? (
                      <div role="group" aria-label={`Confirm revoking ${key.name}`} style={{ display: 'flex', gap: 'var(--space-2)', alignItems: 'center' }}>
                        <span style={{ fontSize: 'var(--text-small)', color: 'var(--color-text-secondary)' }}>
                          Apps using this key lose access immediately.
                        </span>
                        <button
                          type="button"
                          data-testid={`api-key-confirm-revoke-${key.id}`}
                          disabled={revokingId === key.id}
                          onClick={() => handleRevoke(key.id)}
                          style={dangerButton}
                        >
                          {revokingId === key.id ? 'Revoking…' : 'Confirm revoke'}
                        </button>
                        <button type="button" onClick={() => setConfirmRevokeId(null)} style={secondaryButton}>
                          Cancel
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        data-testid={`api-key-revoke-btn-${key.id}`}
                        aria-label={`Revoke ${key.name}`}
                        onClick={() => {
                          setRevokeError(null);
                          setConfirmRevokeId(key.id);
                        }}
                        style={dangerButton}
                      >
                        Revoke
                      </button>
                    ))}
                </div>
                <div style={{ marginTop: 'var(--space-2)', fontSize: 'var(--text-small)', color: 'var(--color-text-secondary)', display: 'flex', gap: 'var(--space-4)', flexWrap: 'wrap' }}>
                  <span>Created {formatDate(key.createdAt)}</span>
                  <span data-testid={`api-key-expiry-${key.id}`}>
                    {state === 'expired' ? 'Expired' : 'Expires'} {formatDate(key.expiresAt)}
                  </span>
                  <span data-testid={`api-key-last-used-${key.id}`}>
                    Last used {key.lastUsedAt ? formatDate(key.lastUsedAt) : 'never'}
                  </span>
                  {key.revokedAt && <span>Revoked {formatDate(key.revokedAt)}</span>}
                </div>
              </li>
            );
          })}
        </ul>
      )}

      {createdKey && (
        <OneTimeKeyDialog created={createdKey} onClose={closeKeyDialog} returnFocusTo={nameInputRef} />
      )}
    </section>
  );
}

function OneTimeKeyDialog({
  created,
  onClose,
  returnFocusTo,
}: {
  created: CreatedApiKey;
  onClose: () => void;
  returnFocusTo: React.RefObject<HTMLElement>;
}) {
  const dialogRef = useRef<HTMLDivElement>(null);
  const copyButtonRef = useRef<HTMLButtonElement>(null);
  const titleId = useId();
  const descId = useId();
  const [copyStatus, setCopyStatus] = useState<'idle' | 'copied' | 'failed'>('idle');

  // Move focus into the dialog on open; give it back to the trigger on close.
  useEffect(() => {
    const trigger = (document.activeElement as HTMLElement | null) ?? returnFocusTo.current;
    copyButtonRef.current?.focus();
    return () => {
      (returnFocusTo.current ?? trigger)?.focus();
    };
  }, [returnFocusTo]);

  function handleKeyDown(e: React.KeyboardEvent) {
    if (e.key === 'Escape') {
      e.stopPropagation();
      onClose();
      return;
    }
    if (e.key !== 'Tab') return;
    const focusable = dialogRef.current?.querySelectorAll<HTMLElement>('button, input, [href], [tabindex]:not([tabindex="-1"])');
    if (!focusable || focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (e.shiftKey && document.activeElement === first) {
      e.preventDefault();
      last.focus();
    } else if (!e.shiftKey && document.activeElement === last) {
      e.preventDefault();
      first.focus();
    }
  }

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(created.key);
      setCopyStatus('copied');
    } catch {
      setCopyStatus('failed');
    }
  }

  return (
    <div
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 1000,
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        background: 'rgba(0, 0, 0, 0.6)',
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descId}
        data-testid="api-key-dialog"
        onKeyDown={handleKeyDown}
        style={{
          width: '100%',
          maxWidth: '560px',
          margin: 'var(--space-4)',
          padding: 'var(--space-6)',
          boxSizing: 'border-box',
          background: 'var(--color-bg-elevated)',
          border: '1px solid var(--color-border-glow)',
          borderRadius: 'var(--radius-large)',
        }}
      >
        <h2 id={titleId} style={{ margin: '0 0 var(--space-3) 0', fontSize: 'var(--text-h3)', fontFamily: 'var(--font-heading)', color: 'var(--color-text-primary)' }}>
          Your new API key
        </h2>
        <p
          id={descId}
          data-testid="api-key-once-notice"
          style={{
            margin: '0 0 var(--space-3) 0',
            padding: 'var(--space-3)',
            borderRadius: 'var(--radius-medium)',
            border: '1px solid var(--color-warning)',
            backgroundColor: 'var(--color-warning-muted)',
            color: 'var(--color-text-primary)',
            fontSize: 'var(--text-body)',
          }}
        >
          <strong>Copy this key now. You won&apos;t see it again.</strong> Only a hash is stored. If you lose it,
          revoke it and create a new one.
        </p>
        <label htmlFor={`${titleId}-key`} style={{ fontSize: 'var(--text-small)', color: 'var(--color-text-secondary)' }}>
          Key for “{created.name}”
        </label>
        <input
          id={`${titleId}-key`}
          data-testid="api-key-value"
          readOnly
          value={created.key}
          onFocus={(e) => e.currentTarget.select()}
          style={{ ...inputStyle, width: '100%', fontFamily: 'var(--font-mono)', margin: '4px 0 var(--space-3) 0' }}
        />
        <div style={{ display: 'flex', gap: 'var(--space-3)', alignItems: 'center', flexWrap: 'wrap' }}>
          <button ref={copyButtonRef} type="button" data-testid="api-key-copy-btn" onClick={handleCopy} style={primaryButton}>
            Copy key
          </button>
          <button type="button" data-testid="api-key-done-btn" onClick={onClose} style={secondaryButton}>
            I&apos;ve saved it
          </button>
          <span role="status" data-testid="api-key-copy-status" style={{ fontSize: 'var(--text-small)', color: copyStatus === 'failed' ? 'var(--color-alert)' : 'var(--color-success)' }}>
            {copyStatus === 'copied' && 'Copied to clipboard'}
            {copyStatus === 'failed' && 'Copy failed. Select the key and copy it manually.'}
          </span>
        </div>
      </div>
    </div>
  );
}
