import { Person, PaginatedResponse, PinnedRememberItem, MoraleStatus } from '@/types/person';
import { ApiError, ApiException } from '@/types/api';
import {
  OneOnOneSeries,
  OneOnOneEntry,
  UpsertSeriesRequest,
  CreateOneOnOneEntryRequest,
  UpdateOneOnOneEntryRequest,
} from '@/types/one-on-one';
import {
  ActionItem,
  ActionItemStatus,
  CreateActionItemRequest,
  UpdateActionItemRequest,
  PaginatedActionItemResponse,
} from '@/types/action-item';
import {
  PdpGoal,
  PdpGoalStatus,
  PdpUpdate,
  CreatePdpGoalRequest,
  UpdatePdpGoalRequest,
  CreatePdpUpdateRequest,
  PaginatedPdpGoalResponse,
  PaginatedPdpUpdateResponse,
} from '@/types/pdp-goal';
import {
  Kudos,
  CreateKudosRequest,
  PaginatedKudosResponse,
} from '@/types/kudos';
import {
  QuickNote,
  QuickNoteStatus,
  CreateQuickNoteRequest,
  UpdateQuickNoteRequest,
  AssignQuickNoteToPersonRequest,
  AttachQuickNoteToEntryRequest,
  ConvertQuickNoteRequest,
  PaginatedQuickNoteResponse,
  MoveDirection,
} from '@/types/quick-note';
import { DashboardResponse } from '@/types/dashboard';
import {
  PaginatedNotificationResponse,
  UnreadCountResponse,
  Notification as NotificationItem,
  MarkAllReadResponse,
} from '@/types/notification';
import { SearchResponse, SearchResultType } from '@/types/search';
import { Workspace, CreateWorkspaceRequest, UpdateWorkspaceRequest, AssignPersonToWorkspaceRequest } from '@/types/workspace';

const API_BASE_URL = process.env.NEXT_PUBLIC_API_BASE_URL || process.env.API_BASE_URL || '/api/v1';

async function fetchWithAuth(url: string, options: RequestInit = {}, token: string): Promise<Response> {
  const response = await fetch(url, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`,
      ...options.headers,
    },
  });

  if (!response.ok) {
    let errorBody: ApiError;
    try {
      errorBody = await response.json();
    } catch {
      errorBody = {
        status: response.status,
        error: response.statusText || 'Error',
        message: response.status === 401 ? 'Authentication failed. Please sign in again.' : `Request failed with status ${response.status}`,
        timestamp: new Date().toISOString(),
      };
    }
    throw new ApiException(errorBody.status, errorBody.error, errorBody.message, errorBody.timestamp);
  }

  return response;
}

export async function createPerson(token: string, data: {
  name: string;
  preferredName?: string;
  roleTitle?: string;
  timezone?: string;
  startDate?: string;
  email?: string;
  tags?: string[];
}): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getPerson(token: string, id: string): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${id}`, {}, token);
  return response.json();
}

export async function updatePerson(token: string, id: string, data: {
  name: string;
  preferredName?: string;
  roleTitle?: string;
  timezone?: string;
  startDate?: string;
  email?: string;
  tags?: string[];
}): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deletePerson(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${id}`, {
    method: 'DELETE',
  }, token);
}

export async function restorePerson(token: string, id: string): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${id}/restore`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function permanentlyDeletePerson(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${id}/permanent`, {
    method: 'DELETE',
  }, token);
}

export async function listDeletedPersons(token: string, params?: {
  page?: number;
  size?: number;
}): Promise<PaginatedResponse<Person>> {
  const searchParams = new URLSearchParams();
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/trash${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function listPersons(token: string, params?: {
  page?: number;
  size?: number;
  tag?: string;
  morale?: MoraleStatus;
  workspace?: string;
}): Promise<PaginatedResponse<Person>> {
  const searchParams = new URLSearchParams();
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());
  if (params?.tag) searchParams.set('tag', params.tag);
  if (params?.morale) searchParams.set('morale', params.morale);
  if (params?.workspace) searchParams.set('workspace', params.workspace);

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function setMorale(token: string, personId: string, data: {
  status: MoraleStatus;
  note?: string;
}): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/morale`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function addRememberItem(
  token: string,
  personId: string,
  data: { text: string; color?: string; tag?: string; sensitive?: boolean }
): Promise<PinnedRememberItem[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/remember-items`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function updateRememberItem(
  token: string,
  personId: string,
  itemId: string,
  data: { text: string; color?: string; tag?: string; sensitive?: boolean }
): Promise<PinnedRememberItem[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/remember-items/${itemId}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function removeRememberItem(token: string, personId: string, itemId: string): Promise<PinnedRememberItem[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/remember-items/${itemId}`, {
    method: 'DELETE',
  }, token);
  return response.json();
}

export async function reorderRememberItems(token: string, personId: string, orderedIds: string[]): Promise<PinnedRememberItem[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/remember-items/reorder`, {
    method: 'PUT',
    body: JSON.stringify({ orderedIds }),
  }, token);
  return response.json();
}

// --- 1:1 Series ---

export async function upsertOneOnOneSeries(token: string, personId: string, data: UpsertSeriesRequest): Promise<OneOnOneSeries> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-series`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getOneOnOneSeries(token: string, personId: string): Promise<OneOnOneSeries> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-series`, {}, token);
  return response.json();
}

// --- 1:1 Entries ---

export async function createOneOnOneEntry(token: string, personId: string, data: CreateOneOnOneEntryRequest): Promise<OneOnOneEntry> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-entries`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getOneOnOneEntry(token: string, personId: string, entryId: string): Promise<OneOnOneEntry> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-entries/${entryId}`, {}, token);
  return response.json();
}

export async function updateOneOnOneEntry(token: string, personId: string, entryId: string, data: UpdateOneOnOneEntryRequest): Promise<OneOnOneEntry> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-entries/${entryId}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteOneOnOneEntry(token: string, personId: string, entryId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/one-on-one-entries/${entryId}`, {
    method: 'DELETE',
  }, token);
}

export async function listOneOnOneEntries(token: string, personId: string, page?: number, size?: number): Promise<PaginatedResponse<OneOnOneEntry>> {
  const searchParams = new URLSearchParams();
  if (page !== undefined) searchParams.set('page', page.toString());
  if (size !== undefined) searchParams.set('size', size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/${personId}/one-on-one-entries${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// --- Action Items ---

export async function createActionItem(token: string, personId: string, data: CreateActionItemRequest): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getActionItem(token: string, personId: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items/${actionItemId}`, {}, token);
  return response.json();
}

export async function updateActionItem(token: string, personId: string, actionItemId: string, data: UpdateActionItemRequest): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items/${actionItemId}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function completeActionItem(token: string, personId: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items/${actionItemId}/complete`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function cancelActionItem(token: string, personId: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items/${actionItemId}/cancel`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function deleteActionItem(token: string, personId: string, actionItemId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/action-items/${actionItemId}`, {
    method: 'DELETE',
  }, token);
}

export async function listActionItemsByPerson(token: string, personId: string, params?: {
  status?: ActionItemStatus;
  page?: number;
  size?: number;
  originatingEntryId?: string;
}): Promise<PaginatedActionItemResponse> {
  const searchParams = new URLSearchParams();
  if (params?.status) searchParams.set('status', params.status);
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());
  if (params?.originatingEntryId) searchParams.set('originatingEntryId', params.originatingEntryId);

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/${personId}/action-items${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function listAllActionItems(token: string, params?: {
  status?: ActionItemStatus;
  overdueOnly?: boolean;
  page?: number;
  size?: number;
}): Promise<PaginatedActionItemResponse> {
  const searchParams = new URLSearchParams();
  if (params?.status) searchParams.set('status', params.status);
  if (params?.overdueOnly) searchParams.set('overdueOnly', 'true');
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/action-items${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// Cross-person (manager-wide) by-id operations. These reach action items regardless of
// whether they are tied to a person — including person-less TODOs (e.g. converted notes).
export async function getActionItemById(token: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/action-items/${actionItemId}`, {}, token);
  return response.json();
}

export async function completeActionItemById(token: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/action-items/${actionItemId}/complete`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function cancelActionItemById(token: string, actionItemId: string): Promise<ActionItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/action-items/${actionItemId}/cancel`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function deleteActionItemById(token: string, actionItemId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/action-items/${actionItemId}`, {
    method: 'DELETE',
  }, token);
}

// --- PDP Goals ---

export async function createPdpGoal(token: string, personId: string, data: CreatePdpGoalRequest): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getPdpGoal(token: string, personId: string, goalId: string): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}`, {}, token);
  return response.json();
}

export async function updatePdpGoal(token: string, personId: string, goalId: string, data: UpdatePdpGoalRequest): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function achievePdpGoal(token: string, personId: string, goalId: string): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/achieve`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function pausePdpGoal(token: string, personId: string, goalId: string): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/pause`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function dropPdpGoal(token: string, personId: string, goalId: string): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/drop`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function resumePdpGoal(token: string, personId: string, goalId: string): Promise<PdpGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/resume`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function deletePdpGoal(token: string, personId: string, goalId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}`, {
    method: 'DELETE',
  }, token);
}

export async function listPdpGoalsByPerson(token: string, personId: string, params?: {
  status?: PdpGoalStatus;
  page?: number;
  size?: number;
}): Promise<PaginatedPdpGoalResponse> {
  const searchParams = new URLSearchParams();
  if (params?.status) searchParams.set('status', params.status);
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/${personId}/pdp-goals${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// --- PDP Updates (Progress Notes) ---

export async function addPdpUpdate(token: string, personId: string, goalId: string, data: CreatePdpUpdateRequest): Promise<PdpUpdate> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/updates`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function listPdpUpdates(token: string, personId: string, goalId: string, params?: {
  page?: number;
  size?: number;
}): Promise<PaginatedPdpUpdateResponse> {
  const searchParams = new URLSearchParams();
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/updates${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function deletePdpUpdate(token: string, personId: string, goalId: string, updateId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/pdp-goals/${goalId}/updates/${updateId}`, {
    method: 'DELETE',
  }, token);
}

// --- Kudos ---

export async function createKudos(token: string, personId: string, data: CreateKudosRequest): Promise<Kudos> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/kudos`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getKudos(token: string, personId: string, kudosId: string): Promise<Kudos> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/kudos/${kudosId}`, {}, token);
  return response.json();
}

export async function deleteKudos(token: string, personId: string, kudosId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/kudos/${kudosId}`, {
    method: 'DELETE',
  }, token);
}

export async function listKudosByPerson(token: string, personId: string, params?: {
  page?: number;
  size?: number;
}): Promise<PaginatedKudosResponse> {
  const searchParams = new URLSearchParams();
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/persons/${personId}/kudos${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function listAllKudos(token: string, params?: {
  page?: number;
  size?: number;
}): Promise<PaginatedKudosResponse> {
  const searchParams = new URLSearchParams();
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/kudos${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// --- Quick Notes ---

export async function createQuickNote(token: string, data: CreateQuickNoteRequest): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getQuickNote(token: string, quickNoteId: string): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}`, {}, token);
  return response.json();
}

export async function updateQuickNote(token: string, quickNoteId: string, data: UpdateQuickNoteRequest): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteQuickNote(token: string, quickNoteId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}`, {
    method: 'DELETE',
  }, token);
}

export async function listQuickNotes(token: string, params?: {
  status?: QuickNoteStatus;
  personId?: string;
  selfAssigned?: boolean;
  tag?: string;
  page?: number;
  size?: number;
}): Promise<PaginatedQuickNoteResponse> {
  const searchParams = new URLSearchParams();
  if (params?.status) searchParams.set('status', params.status);
  if (params?.personId) searchParams.set('personId', params.personId);
  if (params?.selfAssigned !== undefined) searchParams.set('selfAssigned', params.selfAssigned.toString());
  if (params?.tag) searchParams.set('tag', params.tag);
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/quick-notes${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function assignQuickNoteToPerson(token: string, quickNoteId: string, data: AssignQuickNoteToPersonRequest): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/assign`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function assignQuickNoteToSelf(token: string, quickNoteId: string): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/assign-self`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function attachQuickNote(token: string, quickNoteId: string, data: AttachQuickNoteToEntryRequest): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/attach`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function convertQuickNote(token: string, quickNoteId: string, data?: ConvertQuickNoteRequest): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/convert`, {
    method: 'POST',
    body: JSON.stringify(data ?? {}),
  }, token);
  return response.json();
}

export async function archiveQuickNote(token: string, quickNoteId: string): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/archive`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function completeQuickNote(token: string, quickNoteId: string): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/complete`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function moveQuickNote(
  token: string,
  quickNoteId: string,
  direction: MoveDirection
): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/move`, {
    method: 'POST',
    body: JSON.stringify({ direction }),
  }, token);
  return response.json();
}

export async function reorderQuickNote(
  token: string,
  quickNoteId: string,
  targetIndex: number
): Promise<QuickNote> {
  const response = await fetchWithAuth(`${API_BASE_URL}/quick-notes/${quickNoteId}/reorder`, {
    method: 'POST',
    body: JSON.stringify({ targetIndex }),
  }, token);
  return response.json();
}

// ===== Dashboard =====

export async function getDashboard(
  token: string,
  options?: { dueSoonDays?: number; anniversaryLookaheadDays?: number }
): Promise<DashboardResponse> {
  const params = new URLSearchParams();
  if (options?.dueSoonDays !== undefined) {
    params.set('dueSoonDays', options.dueSoonDays.toString());
  }
  if (options?.anniversaryLookaheadDays !== undefined) {
    params.set('anniversaryLookaheadDays', options.anniversaryLookaheadDays.toString());
  }
  const queryString = params.toString();
  const url = `${API_BASE_URL}/dashboard${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}


// ===== Notifications =====

export async function listNotifications(
  token: string,
  params?: { unreadOnly?: boolean; page?: number; size?: number }
): Promise<PaginatedNotificationResponse> {
  const searchParams = new URLSearchParams();
  if (params?.unreadOnly) searchParams.set('unreadOnly', 'true');
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/notifications${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function getUnreadNotificationCount(token: string): Promise<UnreadCountResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/notifications/unread-count`, {}, token);
  return response.json();
}

export async function markNotificationAsRead(token: string, notificationId: string): Promise<NotificationItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/notifications/${notificationId}/read`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function markAllNotificationsAsRead(token: string): Promise<MarkAllReadResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/notifications/read-all`, {
    method: 'POST',
  }, token);
  return response.json();
}


// ===== Search =====

export async function search(
  token: string,
  params: { q: string; type?: SearchResultType[]; page?: number; size?: number }
): Promise<SearchResponse> {
  const searchParams = new URLSearchParams();
  searchParams.set('q', params.q);
  if (params.type && params.type.length > 0) {
    params.type.forEach((t) => searchParams.append('type', t));
  }
  if (params.page !== undefined) searchParams.set('page', params.page.toString());
  if (params.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/search?${queryString}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// --- Person Export ---

export async function exportPersonMarkdown(
  token: string,
  personId: string,
  params?: { dateFrom?: string; dateTo?: string }
): Promise<string> {
  const searchParams = new URLSearchParams();
  if (params?.dateFrom) searchParams.set('dateFrom', params.dateFrom);
  if (params?.dateTo) searchParams.set('dateTo', params.dateTo);

  const queryString = searchParams.toString();
  const url = queryString
    ? `${API_BASE_URL}/persons/${personId}/export?${queryString}`
    : `${API_BASE_URL}/persons/${personId}/export`;

  const response = await fetchWithAuth(url, {}, token);
  return response.text();
}

// --- Review Packet ---

export async function generateReviewPacket(
  token: string,
  personId: string,
  params: { dateFrom: string; dateTo: string }
): Promise<string> {
  const searchParams = new URLSearchParams();
  searchParams.set('dateFrom', params.dateFrom);
  searchParams.set('dateTo', params.dateTo);

  const url = `${API_BASE_URL}/persons/${personId}/review-packet?${searchParams.toString()}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.text();
}

// --- Gamification ---

import { GamificationStats } from '@/types/gamification';

export async function getGamificationStats(
  token: string,
  params?: { heatmapDays?: number }
): Promise<GamificationStats> {
  const searchParams = new URLSearchParams();
  if (params?.heatmapDays !== undefined) searchParams.set('heatmapDays', params.heatmapDays.toString());

  const queryString = searchParams.toString();
  const url = queryString
    ? `${API_BASE_URL}/gamification/stats?${queryString}`
    : `${API_BASE_URL}/gamification/stats`;

  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}


// --- User Settings ---

import { UserSettings, UpdateUserSettingsRequest, AiPrepResponse } from '@/types/settings';

export async function getUserSettings(token: string): Promise<UserSettings> {
  const response = await fetchWithAuth(`${API_BASE_URL}/settings`, {}, token);
  return response.json();
}

export async function updateUserSettings(token: string, data: UpdateUserSettingsRequest): Promise<UserSettings> {
  const response = await fetchWithAuth(`${API_BASE_URL}/settings`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

// --- AI Prep Assistant ---

export async function generateAiAgendaSuggestions(token: string, personId: string): Promise<AiPrepResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/ai-prep`, {
    method: 'POST',
  }, token);
  return response.json();
}

// --- AI Narrative ---

import { AiNarrativeResponse } from '@/types/settings';

export async function generateAiNarrative(
  token: string,
  personId: string,
  params: { dateFrom: string; dateTo: string }
): Promise<AiNarrativeResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/ai-narrative`, {
    method: 'POST',
    body: JSON.stringify(params),
  }, token);
  return response.json();
}

// --- AI Trend Radar ---

import { AiTrendRadarResponse } from '@/types/settings';

export async function generateTrendRadar(
  token: string,
  personId: string
): Promise<AiTrendRadarResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/ai-trend-radar`, {
    method: 'POST',
  }, token);
  return response.json();
}


// --- Bulk Import ---

import { BulkImportResponse } from '@/types/bulk-import';

export async function importPersonsCsv(token: string, file: File): Promise<BulkImportResponse> {
  const formData = new FormData();
  formData.append('file', file);

  const response = await fetch(`${API_BASE_URL}/persons/import`, {
    method: 'POST',
    headers: {
      'Authorization': `Bearer ${token}`,
    },
    body: formData,
  });

  if (!response.ok) {
    let errorBody;
    try {
      errorBody = await response.json();
    } catch {
      errorBody = {
        status: response.status,
        error: response.statusText || 'Error',
        message: `Import failed with status ${response.status}`,
        timestamp: new Date().toISOString(),
      };
    }
    throw new ApiException(errorBody.status, errorBody.error, errorBody.message, errorBody.timestamp);
  }

  return response.json();
}

// --- Audit Log ---

import { PaginatedAuditLogResponse, AuditAction, AuditEntityType } from '@/types/audit-log';

export async function getAuditLog(
  token: string,
  params?: {
    entityType?: AuditEntityType;
    action?: AuditAction;
    page?: number;
    size?: number;
  }
): Promise<PaginatedAuditLogResponse> {
  const searchParams = new URLSearchParams();
  if (params?.entityType) searchParams.set('entityType', params.entityType);
  if (params?.action) searchParams.set('action', params.action);
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/audit-log${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

// ===== Workspaces =====

export async function listWorkspaces(token: string): Promise<Workspace[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/workspaces`, {}, token);
  return response.json();
}

export async function getWorkspace(token: string, id: string): Promise<Workspace> {
  const response = await fetchWithAuth(`${API_BASE_URL}/workspaces/${id}`, {}, token);
  return response.json();
}

export async function createWorkspace(token: string, data: CreateWorkspaceRequest): Promise<Workspace> {
  const response = await fetchWithAuth(`${API_BASE_URL}/workspaces`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function updateWorkspace(token: string, id: string, data: UpdateWorkspaceRequest): Promise<Workspace> {
  const response = await fetchWithAuth(`${API_BASE_URL}/workspaces/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteWorkspace(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/workspaces/${id}`, {
    method: 'DELETE',
  }, token);
}

export async function assignPersonToWorkspace(token: string, personId: string, data: AssignPersonToWorkspaceRequest): Promise<Person> {
  const response = await fetchWithAuth(`${API_BASE_URL}/workspaces/persons/${personId}/workspace`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

// --- AI Coaching ---

import { AiCoachingResponse } from '@/types/settings';

export async function refineKudos(token: string, draft: string): Promise<AiCoachingResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/ai/refine-kudos`, {
    method: 'POST',
    body: JSON.stringify({ draft }),
  }, token);
  return response.json();
}

export async function optimizePdpGoal(
  token: string,
  title: string,
  description?: string | null
): Promise<AiCoachingResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/ai/optimize-pdp-goal`, {
    method: 'POST',
    body: JSON.stringify({ title, description: description || null }),
  }, token);
  return response.json();
}

export async function optimizeStrategyGoal(
  token: string,
  title: string,
  description?: string | null
): Promise<AiCoachingResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/ai/optimize-strategy-goal`, {
    method: 'POST',
    body: JSON.stringify({ title, description: description || null }),
  }, token);
  return response.json();
}

// --- AI Outcome Extraction ---

import { AiExtractionResponse, ApplyOutcomesRequest, ApplyOutcomesResponse } from '@/types/settings';

export async function extractOutcomes(
  token: string,
  personId: string,
  entryId: string
): Promise<AiExtractionResponse> {
  const response = await fetchWithAuth(
    `${API_BASE_URL}/persons/${personId}/one-on-one-entries/${entryId}/extract-outcomes`,
    { method: 'POST' },
    token
  );
  return response.json();
}

export async function applyOutcomes(
  token: string,
  personId: string,
  entryId: string,
  request: ApplyOutcomesRequest
): Promise<ApplyOutcomesResponse> {
  const response = await fetchWithAuth(
    `${API_BASE_URL}/persons/${personId}/one-on-one-entries/${entryId}/apply-outcomes`,
    {
      method: 'POST',
      body: JSON.stringify(request),
    },
    token
  );
  return response.json();
}

import {
  StrategyGoal,
  CreateStrategyGoalRequest,
  UpdateStrategyGoalRequest,
  LinkPdpGoalRequest,
  PaginatedStrategyGoalResponse,
  AlignmentScore,
  AllAlignmentScoresResponse,
  GapAnalysis,
  LinkedPdpGoalInfo,
  StrategyGoalStatus,
  StrategyGoalBasicInfo,
  LinkSuggestion,
} from '@/types/strategy-goal';

export async function createStrategyGoal(
  token: string,
  data: CreateStrategyGoalRequest
): Promise<StrategyGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function getStrategyGoal(token: string, id: string): Promise<StrategyGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${id}`, {}, token);
  return response.json();
}

export async function listStrategyGoals(
  token: string,
  params?: {
    status?: StrategyGoalStatus;
    page?: number;
    size?: number;
  }
): Promise<PaginatedStrategyGoalResponse> {
  const searchParams = new URLSearchParams();
  if (params?.status) searchParams.set('status', params.status);
  if (params?.page !== undefined) searchParams.set('page', params.page.toString());
  if (params?.size !== undefined) searchParams.set('size', params.size.toString());

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/strategy-goals${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function updateStrategyGoal(
  token: string,
  id: string,
  data: UpdateStrategyGoalRequest
): Promise<StrategyGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteStrategyGoal(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${id}`, {
    method: 'DELETE',
  }, token);
}

export async function achieveStrategyGoal(token: string, id: string): Promise<StrategyGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${id}/achieve`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function dropStrategyGoal(token: string, id: string): Promise<StrategyGoal> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${id}/drop`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function linkPdpGoalToStrategyGoal(
  token: string,
  strategyGoalId: string,
  data: LinkPdpGoalRequest
): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${strategyGoalId}/links`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
}

export async function unlinkPdpGoalFromStrategyGoal(
  token: string,
  strategyGoalId: string,
  pdpGoalId: string
): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${strategyGoalId}/links/${pdpGoalId}`, {
    method: 'DELETE',
  }, token);
}

export async function getLinkedPdpGoals(
  token: string,
  strategyGoalId: string
): Promise<LinkedPdpGoalInfo[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${strategyGoalId}/links`, {}, token);
  return response.json();
}

export async function getAlignmentScore(
  token: string,
  strategyGoalId: string
): Promise<AlignmentScore> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/${strategyGoalId}/alignment`, {}, token);
  return response.json();
}

export async function getAllAlignmentScores(token: string): Promise<AllAlignmentScoresResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/alignment`, {}, token);
  return response.json();
}

export async function getGapAnalysis(token: string): Promise<GapAnalysis> {
  const response = await fetchWithAuth(`${API_BASE_URL}/strategy-goals/gap-analysis`, {}, token);
  return response.json();
}

export async function getStrategyGoalsByPdpGoal(
  token: string,
  personId: string,
  pdpGoalId: string
): Promise<StrategyGoalBasicInfo[]> {
  const response = await fetchWithAuth(
    `${API_BASE_URL}/persons/${personId}/pdp-goals/${pdpGoalId}/strategy-goals`,
    {},
    token
  );
  return response.json();
}

export interface AiLinkSuggestionsResponse {
  suggestions?: LinkSuggestion[];
  error?: string;
}

export async function generateAiLinkSuggestions(token: string): Promise<AiLinkSuggestionsResponse> {
  const response = await fetchWithAuth(
    `${API_BASE_URL}/strategy-goals/ai-suggestions`,
    { method: 'POST' },
    token
  );
  return response.json();
}


// --- Triage Queue ---

import { TriageQueueResponse, TriageHintResponse, SnoozeActionItemRequest, TriageFilters } from '@/types/triage';

export async function getTriageQueue(
  token: string,
  filters?: TriageFilters
): Promise<TriageQueueResponse> {
  const searchParams = new URLSearchParams();
  if (filters?.type) searchParams.set('type', filters.type);
  if (filters?.scope) searchParams.set('scope', filters.scope);
  if (filters?.personId) searchParams.set('personId', filters.personId);
  if (filters?.workspaceId && filters.workspaceId.length > 0) {
    filters.workspaceId.forEach((id) => searchParams.append('workspaceId', id));
  }

  const queryString = searchParams.toString();
  const url = `${API_BASE_URL}/triage${queryString ? `?${queryString}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function getTriageHint(
  token: string,
  itemId: string
): Promise<TriageHintResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/triage/items/${itemId}/hint`, {
    method: 'POST',
  }, token);
  return response.json();
}

export async function snoozeTriageItem(
  token: string,
  personId: string,
  actionItemId: string,
  request: SnoozeActionItemRequest
): Promise<ActionItem> {
  const response = await fetchWithAuth(
    `${API_BASE_URL}/triage/persons/${personId}/action-items/${actionItemId}/snooze`,
    {
      method: 'POST',
      body: JSON.stringify(request),
    },
    token
  );
  return response.json();
}

// --- AI Command Terminal ---

import { AiCommandResponse, PersonDirectoryEntry } from '@/types/settings';

export async function parseAiCommand(token: string, input: string): Promise<AiCommandResponse> {
  const response = await fetchWithAuth(`${API_BASE_URL}/ai/command`, {
    method: 'POST',
    body: JSON.stringify({ input }),
  }, token);
  return response.json();
}

export async function getPersonDirectory(token: string): Promise<PersonDirectoryEntry[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/ai/command/directory`, {}, token);
  return response.json();
}

// --- Feedback Links feature ---

import {
  FeedbackTemplate,
  FeedbackTemplateDraft,
  SaveFeedbackTemplateRequest,
  FeedbackLink,
  CreateFeedbackLinkRequest,
  BulkCreateFeedbackLinkRequest,
  BulkFeedbackLinkResult,
  FeedbackResponseItem,
  UpdateFeedbackResponseRequest,
  ConvertFeedbackResponseRequest,
  FeedbackResponseStatus,
  FeedbackAnalytics,
  FeedbackSummary,
  PublicFeedbackForm,
  PublicFeedbackSubmission,
} from '@/types/feedback';

// Templates

export async function listFeedbackTemplates(token: string): Promise<FeedbackTemplate[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-templates`, {}, token);
  return response.json();
}

export async function getFeedbackTemplate(token: string, id: string): Promise<FeedbackTemplate> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-templates/${id}`, {}, token);
  return response.json();
}

export async function getFeedbackStarterTemplates(token: string): Promise<FeedbackTemplateDraft[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-templates/starters`, {}, token);
  return response.json();
}

export async function createFeedbackTemplate(token: string, data: SaveFeedbackTemplateRequest): Promise<FeedbackTemplate> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-templates`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function updateFeedbackTemplate(token: string, id: string, data: SaveFeedbackTemplateRequest): Promise<FeedbackTemplate> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-templates/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteFeedbackTemplate(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/feedback-templates/${id}`, { method: 'DELETE' }, token);
}

/**
 * Ask AI to draft a template from a brief. Returns { draft } on success or { error } when
 * the AI is unavailable or produced unusable output (HTTP 422).
 */
export async function generateFeedbackTemplate(
  token: string,
  brief: string
): Promise<{ draft?: FeedbackTemplateDraft; error?: string }> {
  const response = await fetch(`${API_BASE_URL}/feedback-templates/ai-generate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: JSON.stringify({ brief }),
  });
  if (response.ok) return { draft: await response.json() };
  try {
    const body = await response.json();
    return { error: body.message || 'Failed to generate template' };
  } catch {
    return { error: 'Failed to generate template' };
  }
}

// Links

export async function listFeedbackLinks(token: string, personId: string): Promise<FeedbackLink[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/feedback-links`, {}, token);
  return response.json();
}

export async function createFeedbackLink(token: string, personId: string, data: CreateFeedbackLinkRequest): Promise<FeedbackLink> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/feedback-links`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function bulkCreateFeedbackLinks(token: string, data: BulkCreateFeedbackLinkRequest): Promise<BulkFeedbackLinkResult> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-links/bulk`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function revokeFeedbackLink(token: string, linkId: string): Promise<FeedbackLink> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-links/${linkId}/revoke`, { method: 'POST' }, token);
  return response.json();
}

export async function extendFeedbackLink(token: string, linkId: string, expiresInDays: number): Promise<FeedbackLink> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-links/${linkId}/extend`, {
    method: 'POST',
    body: JSON.stringify({ expiresInDays }),
  }, token);
  return response.json();
}

// Responses

export async function listFeedbackResponses(
  token: string,
  personId: string,
  params?: { status?: FeedbackResponseStatus; flagged?: boolean }
): Promise<FeedbackResponseItem[]> {
  const sp = new URLSearchParams();
  if (params?.status) sp.set('status', params.status);
  if (params?.flagged !== undefined) sp.set('flagged', String(params.flagged));
  const qs = sp.toString();
  const url = `${API_BASE_URL}/persons/${personId}/feedback-responses${qs ? `?${qs}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function updateFeedbackResponse(token: string, responseId: string, data: UpdateFeedbackResponseRequest): Promise<FeedbackResponseItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-responses/${responseId}`, {
    method: 'PATCH',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function deleteFeedbackResponse(token: string, responseId: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/feedback-responses/${responseId}`, { method: 'DELETE' }, token);
}

export async function bulkUpdateFeedbackResponses(
  token: string,
  data: { responseIds: string[]; action: 'APPROVE' | 'DELETE' }
): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/feedback-responses/bulk`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
}

export async function convertFeedbackResponse(token: string, responseId: string, data: ConvertFeedbackResponseRequest): Promise<FeedbackResponseItem> {
  const response = await fetchWithAuth(`${API_BASE_URL}/feedback-responses/${responseId}/convert`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

// Analytics & summaries

export async function getFeedbackAnalytics(
  token: string,
  personId: string,
  params?: { from?: string; to?: string; bucket?: 'MONTH' | 'QUARTER' }
): Promise<FeedbackAnalytics> {
  const sp = new URLSearchParams();
  if (params?.from) sp.set('from', params.from);
  if (params?.to) sp.set('to', params.to);
  if (params?.bucket) sp.set('bucket', params.bucket);
  const qs = sp.toString();
  const url = `${API_BASE_URL}/persons/${personId}/feedback-analytics${qs ? `?${qs}` : ''}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.json();
}

export async function listFeedbackSummaries(token: string, personId: string): Promise<FeedbackSummary[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/feedback-summaries`, {}, token);
  return response.json();
}

export async function generateFeedbackSummary(
  token: string,
  personId: string,
  params?: { from?: string; to?: string }
): Promise<{ content?: string; error?: string }> {
  const response = await fetch(`${API_BASE_URL}/persons/${personId}/feedback-summary/generate`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
    body: JSON.stringify({ from: params?.from || null, to: params?.to || null }),
  });
  if (response.ok) return response.json();
  try {
    const body = await response.json();
    return { error: body.message || 'Failed to generate summary' };
  } catch {
    return { error: 'Failed to generate summary' };
  }
}

export async function saveFeedbackSummary(
  token: string,
  personId: string,
  data: { periodFrom: string; periodTo: string; content: string; responseCount: number }
): Promise<FeedbackSummary> {
  const response = await fetchWithAuth(`${API_BASE_URL}/persons/${personId}/feedback-summaries`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

// Export (Markdown text / PDF blob)

export async function exportFeedbackMarkdown(
  token: string,
  personId: string,
  params?: { ids?: string[] }
): Promise<string> {
  const sp = new URLSearchParams();
  sp.set('format', 'md');
  if (params?.ids?.length) sp.set('ids', params.ids.join(','));
  const url = `${API_BASE_URL}/persons/${personId}/feedback-export?${sp.toString()}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.text();
}

export async function exportFeedbackPdf(
  token: string,
  personId: string,
  params?: { ids?: string[] }
): Promise<Blob> {
  const sp = new URLSearchParams();
  sp.set('format', 'pdf');
  if (params?.ids?.length) sp.set('ids', params.ids.join(','));
  const url = `${API_BASE_URL}/persons/${personId}/feedback-export?${sp.toString()}`;
  const response = await fetchWithAuth(url, {}, token);
  return response.blob();
}

// --- Public feedback form (NO authentication) ---

export async function getPublicFeedbackForm(token: string): Promise<PublicFeedbackForm> {
  const response = await fetch(`${API_BASE_URL}/public/feedback/${encodeURIComponent(token)}`, {
    headers: { 'Content-Type': 'application/json' },
  });
  if (!response.ok) {
    let body: ApiError;
    try {
      body = await response.json();
    } catch {
      body = { status: response.status, error: response.statusText || 'Error', message: 'Failed to load form', timestamp: new Date().toISOString() };
    }
    throw new ApiException(body.status, body.error, body.message, body.timestamp);
  }
  return response.json();
}

export async function submitPublicFeedback(token: string, submission: PublicFeedbackSubmission): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/public/feedback/${encodeURIComponent(token)}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(submission),
  });
  if (!response.ok) {
    let body: ApiError;
    try {
      body = await response.json();
    } catch {
      body = { status: response.status, error: response.statusText || 'Error', message: 'Failed to submit feedback', timestamp: new Date().toISOString() };
    }
    throw new ApiException(body.status, body.error, body.message, body.timestamp);
  }
}

// --- API keys ---

import { ApiKey, CreateApiKeyRequest, CreatedApiKey } from '@/types/api-key';

export async function listApiKeys(token: string): Promise<ApiKey[]> {
  const response = await fetchWithAuth(`${API_BASE_URL}/api-keys`, {}, token);
  return response.json();
}

export async function createApiKey(token: string, data: CreateApiKeyRequest): Promise<CreatedApiKey> {
  const response = await fetchWithAuth(`${API_BASE_URL}/api-keys`, {
    method: 'POST',
    body: JSON.stringify(data),
  }, token);
  return response.json();
}

export async function revokeApiKey(token: string, id: string): Promise<void> {
  await fetchWithAuth(`${API_BASE_URL}/api-keys/${id}`, { method: 'DELETE' }, token);
}
