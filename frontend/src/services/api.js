const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/api/v1';

export async function apiRequest(endpoint, method = 'GET', body = null) {
  const token = localStorage.getItem('aegis_token');
  const headers = {
    'Content-Type': 'application/json',
    'Accept': 'application/json',
  };

  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const options = {
    method,
    headers,
  };

  if (body) {
    options.body = JSON.stringify(body);
  }

  const response = await fetch(`${API_BASE_URL}${endpoint}`, options);

  let data = null;
  const contentType = response.headers.get('content-type');
  if (contentType && contentType.includes('application/json')) {
    data = await response.json();
  }

  if (!response.ok) {
    const errorMsg = data?.message || data?.error || `Request failed with status ${response.status}`;
    throw new Error(errorMsg);
  }

  return data;
}

export const authApi = {
  register: (fullName, email, password) =>
    apiRequest('/auth/register', 'POST', { fullName, email, password }),

  login: (email, password) =>
    apiRequest('/auth/login', 'POST', { email, password }),

  getProfile: () =>
    apiRequest('/auth/me', 'GET'),

  createWalletChallenge: (walletAddress) =>
    apiRequest('/auth/wallet/challenge', 'POST', { walletAddress }),

  verifyWallet: (challengeId, walletAddress, signature) =>
    apiRequest('/auth/wallet/verify', 'POST', { challengeId, walletAddress, signature }),
};

export const eventApi = {
  listEvents: (page = 0, size = 20, status = null) => {
    let url = `/events?page=${page}&size=${size}`;
    if (status) {
      url += `&status=${status}`;
    }
    return apiRequest(url, 'GET');
  },

  getEvent: (eventId) =>
    apiRequest(`/events/${eventId}`, 'GET'),

  createEvent: (eventData) =>
    apiRequest('/events', 'POST', eventData),

  updateEvent: (eventId, updateData) =>
    apiRequest(`/events/${eventId}`, 'PUT', updateData),

  cancelEvent: (eventId) =>
    apiRequest(`/events/${eventId}/cancel`, 'PATCH'),

  registerOnChain: (eventId, transactionHash) =>
    apiRequest(`/events/${eventId}/register-on-chain`, 'POST', { transactionHash }),
};

export const ticketApi = {
  purchaseTicket: (eventId, transactionHash) =>
    apiRequest(`/events/${eventId}/tickets/purchase`, 'POST', { transactionHash }),

  getMyTickets: (page = 0, size = 20) =>
    apiRequest(`/tickets/me?page=${page}&size=${size}`, 'GET'),

  getTicket: (ticketId) =>
    apiRequest(`/tickets/${ticketId}`, 'GET'),

  generateQr: (ticketId) =>
    apiRequest(`/tickets/${ticketId}/qr`, 'POST'),
};

export const entryApi = {
  verifyEntry: (qrPayload, scannerEventId = null) =>
    apiRequest('/entry/verify', 'POST', { qrPayload, scannerEventId }),
};

export const resaleApi = {
  createListing: (ticketId, resalePrice, transactionHash, reservationDurationSeconds, reservedBuyerWallet) =>
    apiRequest(`/tickets/${ticketId}/resale`, 'POST', {
      resalePrice,
      transactionHash,
      reservationDurationSeconds,
      reservedBuyerWallet,
    }),

  listResales: (page = 0, size = 20, eventId = null) => {
    let url = `/resale?page=${page}&size=${size}`;
    if (eventId) {
      url += `&eventId=${eventId}`;
    }
    return apiRequest(url, 'GET');
  },

  getListing: (listingId) =>
    apiRequest(`/resale/${listingId}`, 'GET'),

  purchaseResale: (listingId, transactionHash) =>
    apiRequest(`/resale/${listingId}/purchase`, 'POST', { transactionHash }),

  cancelListing: (listingId, transactionHash) =>
    apiRequest(`/resale/${listingId}/cancel`, 'POST', { transactionHash }),
};

export const waitlistApi = {
  joinWaitlist: (eventId) =>
    apiRequest(`/events/${eventId}/waitlist`, 'POST'),

  getStatus: (eventId) =>
    apiRequest(`/events/${eventId}/waitlist/status`, 'GET'),

  getNextBuyer: (eventId) =>
    apiRequest(`/events/${eventId}/waitlist/next-buyer`, 'GET'),

  leaveWaitlist: (eventId) =>
    apiRequest(`/events/${eventId}/waitlist`, 'DELETE'),
};


