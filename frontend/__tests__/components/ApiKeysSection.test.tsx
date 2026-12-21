import React from 'react';
import { render, screen, waitFor, fireEvent, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import ApiKeysSection from '@/components/settings/ApiKeysSection';

jest.mock('@/lib/api-client', () => ({
  listApiKeys: jest.fn(),
  createApiKey: jest.fn(),
  revokeApiKey: jest.fn(),
}));
jest.mock('@/lib/useStableToken', () => ({ useStableToken: jest.fn() }));

import { listApiKeys, createApiKey, revokeApiKey } from '@/lib/api-client';
import { useStableToken } from '@/lib/useStableToken';
import { ApiKey, CreatedApiKey } from '@/types/api-key';

const mockList = listApiKeys as jest.MockedFunction<typeof listApiKeys>;
const mockCreate = createApiKey as jest.MockedFunction<typeof createApiKey>;
const mockRevoke = revokeApiKey as jest.MockedFunction<typeof revokeApiKey>;
const mockToken = useStableToken as jest.MockedFunction<typeof useStableToken>;

const DAY = 24 * 60 * 60 * 1000;
const iso = (offsetDays: number) => new Date(Date.now() + offsetDays * DAY).toISOString();

function key(partial: Partial<ApiKey> & { id: string; name: string }): ApiKey {
  return {
    prefix: 'ccp_AbCd',
    scopes: ['directory:read'],
    expiresAt: iso(60),
    lastUsedAt: null,
    createdAt: iso(-1),
    revokedAt: null,
    ...partial,
  };
}

const SECRET = 'ccp_' + 'Z'.repeat(43);
const created: CreatedApiKey = {
  id: 'new-1',
  name: 'Notes sync',
  prefix: 'ccp_ZZZZ',
  scopes: ['directory:read'],
  expiresAt: iso(90),
  createdAt: iso(0),
  key: SECRET,
};

describe('ApiKeysSection', () => {
  let writeText: jest.Mock;

  beforeEach(() => {
    jest.clearAllMocks();
    mockToken.mockReturnValue({ getToken: () => 'tok', isAuthenticated: true, status: 'authenticated' } as ReturnType<typeof useStableToken>);
    mockList.mockResolvedValue([]);
    writeText = jest.fn().mockResolvedValue(undefined);
    Object.assign(navigator, { clipboard: { writeText } });
  });

  describe('list states', () => {
    it('shows a loading state', () => {
      mockList.mockReturnValue(new Promise(() => {}));
      render(<ApiKeysSection />);
      expect(screen.getByTestId('api-keys-loading')).toBeInTheDocument();
    });

    it('shows an empty state', async () => {
      render(<ApiKeysSection />);
      expect(await screen.findByTestId('api-keys-empty')).toHaveTextContent(/No API keys yet/);
    });

    it('shows an error with retry', async () => {
      mockList.mockRejectedValueOnce(new Error('boom'));
      render(<ApiKeysSection />);
      expect(await screen.findByRole('alert')).toHaveTextContent('boom');

      mockList.mockResolvedValueOnce([key({ id: 'a', name: 'Alpha' })]);
      fireEvent.click(screen.getByTestId('api-keys-retry-btn'));
      expect(await screen.findByText('Alpha')).toBeInTheDocument();
    });

    it('lists keys with prefix, expiry and last used, and never a full key', async () => {
      mockList.mockResolvedValue([
        key({ id: 'a', name: 'Alpha', lastUsedAt: iso(-2) }),
        key({ id: 'b', name: 'Beta', lastUsedAt: null }),
      ]);
      render(<ApiKeysSection />);
      expect(await screen.findByText('Alpha')).toBeInTheDocument();
      expect(screen.getAllByText('ccp_AbCd…')).toHaveLength(2);
      expect(screen.getByTestId('api-key-last-used-b')).toHaveTextContent('Last used never');
      expect(screen.getByTestId('api-key-last-used-a')).not.toHaveTextContent('never');
      expect(screen.getByTestId('api-key-expiry-a')).toHaveTextContent(/^Expires /);
    });

    it('flags keys expiring within 14 days with text, and marks expired and revoked keys', async () => {
      mockList.mockResolvedValue([
        key({ id: 'soon', name: 'Soon', expiresAt: iso(10) }),
        key({ id: 'later', name: 'Later', expiresAt: iso(20) }),
        key({ id: 'old', name: 'Old', expiresAt: iso(-1) }),
        key({ id: 'rev', name: 'Rev', revokedAt: iso(-3) }),
      ]);
      render(<ApiKeysSection />);
      await screen.findByText('Soon');
      expect(screen.getByTestId('api-key-badge-soon')).toHaveTextContent('Expires soon');
      expect(screen.queryByTestId('api-key-badge-later')).not.toBeInTheDocument();
      expect(screen.getByTestId('api-key-badge-old')).toHaveTextContent('Expired');
      expect(screen.getByTestId('api-key-badge-rev')).toHaveTextContent('Revoked');
      // revoked and expired keys cannot be revoked again
      expect(screen.queryByTestId('api-key-revoke-btn-rev')).not.toBeInTheDocument();
      expect(screen.getByTestId('api-key-revoke-btn-soon')).toBeInTheDocument();
    });
  });

  describe('create', () => {
    it('has labelled controls and disables Create until a name is entered', async () => {
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      expect(screen.getByLabelText('Name')).toBeInTheDocument();
      expect(screen.getByLabelText('Expires after')).toHaveValue('90');
      expect(screen.getByTestId('api-key-create-btn')).toBeDisabled();
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      expect(screen.getByTestId('api-key-create-btn')).toBeEnabled();
    });

    it('sends name and chosen expiry, then shows the key once in a labelled dialog', async () => {
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');

      fireEvent.change(screen.getByLabelText('Name'), { target: { value: '  Notes sync ' } });
      fireEvent.change(screen.getByLabelText('Expires after'), { target: { value: '30' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));

      const dialog = await screen.findByRole('dialog');
      expect(mockCreate).toHaveBeenCalledWith('tok', { name: 'Notes sync', expiresInDays: 30 });
      expect(dialog).toHaveAttribute('aria-modal', 'true');
      expect(dialog).toHaveAccessibleName('Your new API key');
      expect(within(dialog).getByTestId('api-key-value')).toHaveValue(SECRET);
      expect(within(dialog).getByTestId('api-key-once-notice')).toHaveTextContent("You won't see it again");
      expect(dialog).toHaveAccessibleDescription(/won't see it again/);
    });

    it('moves focus into the dialog, copies the key, and reports success', async () => {
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));

      const copy = await screen.findByTestId('api-key-copy-btn');
      await waitFor(() => expect(copy).toHaveFocus());

      fireEvent.click(copy);
      await waitFor(() => expect(writeText).toHaveBeenCalledWith(SECRET));
      expect(await screen.findByTestId('api-key-copy-status')).toHaveTextContent('Copied to clipboard');
    });

    it('tells the user to copy manually when the clipboard fails', async () => {
      writeText.mockRejectedValue(new Error('denied'));
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      fireEvent.click(await screen.findByTestId('api-key-copy-btn'));
      expect(await screen.findByTestId('api-key-copy-status')).toHaveTextContent(/Copy failed/);
    });

    it('closing the dialog removes the key from the page and restores focus to the name field', async () => {
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      await screen.findByRole('dialog');

      fireEvent.click(screen.getByTestId('api-key-done-btn'));
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
      expect(document.body).not.toHaveTextContent(SECRET);
      expect(document.querySelector('input[value^="ccp_"]')).toBeNull();
      expect(screen.getByLabelText('Name')).toHaveFocus();
    });

    it('closes on Escape', async () => {
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      const dialog = await screen.findByRole('dialog');
      fireEvent.keyDown(dialog, { key: 'Escape' });
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('traps Tab focus inside the dialog', async () => {
      mockCreate.mockResolvedValue(created);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      const dialog = await screen.findByRole('dialog');

      const done = within(dialog).getByTestId('api-key-done-btn');
      done.focus();
      fireEvent.keyDown(dialog, { key: 'Tab' }); // last element: wraps to first
      expect(within(dialog).getByTestId('api-key-value')).toHaveFocus();

      fireEvent.keyDown(dialog, { key: 'Tab', shiftKey: true }); // first element: wraps to last
      expect(done).toHaveFocus();
    });

    it('the key is not shown anywhere after the list refreshes', async () => {
      mockCreate.mockResolvedValue(created);
      mockList.mockResolvedValueOnce([]).mockResolvedValue([key({ id: 'new-1', name: 'Notes sync', prefix: 'ccp_ZZZZ' })]);
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      await screen.findByRole('dialog');
      fireEvent.click(screen.getByTestId('api-key-done-btn'));
      expect(await screen.findByTestId('api-key-row-new-1')).toBeInTheDocument();
      expect(screen.getByText('ccp_ZZZZ…')).toBeInTheDocument();
      expect(document.body).not.toHaveTextContent(SECRET);
    });

    it('shows the server error when creation fails and shows no dialog', async () => {
      mockCreate.mockRejectedValue(new Error('Active API key limit of 10 reached. Revoke a key first.'));
      render(<ApiKeysSection />);
      await screen.findByTestId('api-keys-empty');
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Notes sync' } });
      fireEvent.click(screen.getByTestId('api-key-create-btn'));
      expect(await screen.findByTestId('api-key-create-error')).toHaveTextContent(/limit of 10/);
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('disables creation when 10 keys are active', async () => {
      mockList.mockResolvedValue(Array.from({ length: 10 }, (_, i) => key({ id: `k${i}`, name: `Key ${i}` })));
      render(<ApiKeysSection />);
      await screen.findByText('Key 0');
      expect(screen.getByTestId('api-key-limit-note')).toBeInTheDocument();
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'One more' } });
      expect(screen.getByTestId('api-key-create-btn')).toBeDisabled();
    });

    it('revoked and expired keys do not count against the limit', async () => {
      mockList.mockResolvedValue([
        ...Array.from({ length: 9 }, (_, i) => key({ id: `k${i}`, name: `Key ${i}` })),
        key({ id: 'r', name: 'Revoked one', revokedAt: iso(-1) }),
        key({ id: 'e', name: 'Expired one', expiresAt: iso(-1) }),
      ]);
      render(<ApiKeysSection />);
      await screen.findByText('Key 0');
      expect(screen.queryByTestId('api-key-limit-note')).not.toBeInTheDocument();
    });
  });

  describe('revoke', () => {
    it('asks for confirmation, revokes, and refreshes the list', async () => {
      mockList.mockResolvedValueOnce([key({ id: 'a', name: 'Alpha' })]).mockResolvedValue([
        key({ id: 'a', name: 'Alpha', revokedAt: iso(0) }),
      ]);
      mockRevoke.mockResolvedValue(undefined);
      render(<ApiKeysSection />);
      await screen.findByText('Alpha');

      fireEvent.click(screen.getByRole('button', { name: 'Revoke Alpha' }));
      expect(mockRevoke).not.toHaveBeenCalled();
      expect(screen.getByRole('group', { name: 'Confirm revoking Alpha' })).toBeInTheDocument();

      fireEvent.click(screen.getByTestId('api-key-confirm-revoke-a'));
      await waitFor(() => expect(mockRevoke).toHaveBeenCalledWith('tok', 'a'));
      expect(await screen.findByTestId('api-key-badge-a')).toHaveTextContent('Revoked');
      expect(screen.queryByTestId('api-key-revoke-btn-a')).not.toBeInTheDocument();
    });

    it('cancel leaves the key alone', async () => {
      mockList.mockResolvedValue([key({ id: 'a', name: 'Alpha' })]);
      render(<ApiKeysSection />);
      await screen.findByText('Alpha');
      fireEvent.click(screen.getByTestId('api-key-revoke-btn-a'));
      fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
      expect(mockRevoke).not.toHaveBeenCalled();
      expect(screen.getByTestId('api-key-revoke-btn-a')).toBeInTheDocument();
    });

    it('shows an error when revoking fails', async () => {
      mockList.mockResolvedValue([key({ id: 'a', name: 'Alpha' })]);
      mockRevoke.mockRejectedValue(new Error('API key not found'));
      render(<ApiKeysSection />);
      await screen.findByText('Alpha');
      fireEvent.click(screen.getByTestId('api-key-revoke-btn-a'));
      fireEvent.click(screen.getByTestId('api-key-confirm-revoke-a'));
      expect(await screen.findByTestId('api-key-revoke-error')).toHaveTextContent('API key not found');
    });
  });
});
