import { listApiKeys, createApiKey, revokeApiKey } from '@/lib/api-client';

const mockFetch = jest.fn();
global.fetch = mockFetch;

describe('API keys client', () => {
  beforeEach(() => mockFetch.mockReset());

  it('lists keys with the bearer token', async () => {
    mockFetch.mockResolvedValueOnce({ ok: true, json: async () => [{ id: '1' }] });
    await expect(listApiKeys('tok')).resolves.toEqual([{ id: '1' }]);
    const [url, init] = mockFetch.mock.calls[0];
    expect(url).toMatch(/\/api-keys$/);
    expect(init.headers.Authorization).toBe('Bearer tok');
  });

  it('creates a key with POST and a JSON body', async () => {
    mockFetch.mockResolvedValueOnce({ ok: true, json: async () => ({ id: '1', key: 'ccp_x' }) });
    await expect(createApiKey('tok', { name: 'n', expiresInDays: 30 })).resolves.toEqual({ id: '1', key: 'ccp_x' });
    const [, init] = mockFetch.mock.calls[0];
    expect(init.method).toBe('POST');
    expect(JSON.parse(init.body)).toEqual({ name: 'n', expiresInDays: 30 });
  });

  it('revokes a key with DELETE', async () => {
    mockFetch.mockResolvedValueOnce({ ok: true, status: 204 });
    await revokeApiKey('tok', 'abc');
    const [url, init] = mockFetch.mock.calls[0];
    expect(url).toMatch(/\/api-keys\/abc$/);
    expect(init.method).toBe('DELETE');
  });

  it('surfaces the server error message', async () => {
    mockFetch.mockResolvedValueOnce({
      ok: false,
      status: 409,
      json: async () => ({ status: 409, error: 'Conflict', message: 'Active API key limit of 10 reached.', timestamp: 't' }),
    });
    await expect(createApiKey('tok', { name: 'n' })).rejects.toThrow('Active API key limit of 10 reached.');
  });
});
