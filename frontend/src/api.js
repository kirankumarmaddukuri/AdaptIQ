const API_BASE = '/api';
let refreshInFlight = null;

async function fetchWithFallback(url, config) {
  try {
    return await fetch(url, config);
  } catch (networkErr) {
    if (url.startsWith('/api')) {
      return fetch(`http://localhost:8080${url}`, config);
    }
    throw networkErr;
  }
}

async function refreshAccessToken() {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const res = await fetchWithFallback(`${API_BASE}/auth/refresh`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
      });
      if (!res.ok) throw new Error('Session refresh failed.');
      const data = await res.json();
      if (!data.authToken) throw new Error('Session refresh returned no access token.');
      try { localStorage.setItem('adaptiq_token', data.authToken); } catch { /* Ignore storage errors */ }
      return data.authToken;
    })().finally(() => { refreshInFlight = null; });
  }
  return refreshInFlight;
}

function clearStoredAuth() {
  try {
    localStorage.removeItem('adaptiq_token');
    localStorage.removeItem('adaptiq_user');
    window.dispatchEvent(new CustomEvent('adaptiq:unauthorized'));
  } catch { /* Ignore storage errors */ }
}

async function request(path, options = {}) {
  const url = `${API_BASE}${path}`;
  let token = null;
  try {
    token = localStorage.getItem('adaptiq_token');
  } catch {
    // Ignore storage access errors
  }

  const config = {
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
    ...options,
  };

  try {
    let res = await fetchWithFallback(url, config);
    if (res.status === 401 && !path.startsWith('/auth/')) {
      try {
        const refreshedToken = await refreshAccessToken();
        const retryConfig = {
          ...config,
          headers: { ...config.headers, Authorization: `Bearer ${refreshedToken}` },
        };
        res = await fetchWithFallback(url, retryConfig);
      } catch {
        clearStoredAuth();
        throw new Error('Your session expired. Please sign in again.');
      }
    }

    if (res.status === 401 && !path.startsWith('/auth/')) clearStoredAuth();

    if (!res.ok) {
      const errorBody = await res.text();
      let message = errorBody || res.statusText;
      try {
        const parsed = JSON.parse(errorBody);
        message = parsed.message || message;
      } catch {
        // Keep the plain response when the server does not return JSON.
      }
      throw new Error(message);
    }
    return await res.json();
  } catch (err) {
    console.error(`Request to ${url} failed:`, err);
    throw err;
  }
}

export const api = {
  // Auth & Profile
  verifyAuth: (email, displayName, uid) =>
    request('/auth/verify', {
      method: 'POST',
      body: JSON.stringify({ email, displayName, uid }),
    }),
  register: (displayName, email, password, roleId, rememberMe = false) =>
    request('/auth/register', {
      method: 'POST',
      body: JSON.stringify({ displayName, email, password, roleId, rememberMe: String(rememberMe) }),
    }),
  login: (email, password, rememberMe = false) =>
    request('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password, rememberMe: String(rememberMe) }),
    }),
  logout: () => request('/auth/logout', { method: 'POST' }),

  getUserProfile: (userId) =>
    request(`/users/profile?userId=${encodeURIComponent(userId)}`),

  getUser: (userId) =>
    request(`/users/${encodeURIComponent(userId)}`),

  switchUserRole: (userId, roleId) =>
    request(`/users/${encodeURIComponent(userId)}/switch-role`, {
      method: 'POST',
      body: JSON.stringify({ roleId }),
    }),

  getSystemInfo: () => request('/system/info'),

  // Roles
  getRoles: () => request('/roles'),
  getRoleById: (roleId) => request(`/roles/${encodeURIComponent(roleId)}`),
  getCompetenciesForRole: (roleId) => request(`/roles/${encodeURIComponent(roleId)}/competencies`),

  // Assessment
  generateAssessment: (userId, roleId) =>
    request('/assessment/generate', {
      method: 'POST',
      body: JSON.stringify({ userId, roleId }),
    }),

  submitAssessment: (submission) =>
    request('/assessment/submit', {
      method: 'POST',
      body: JSON.stringify(submission),
    }),

  getAssessmentResult: (quizId) =>
    request(`/assessment/result/${encodeURIComponent(quizId)}`),

  // Learning Path
  generateLearningPath: (userId, roleId = null) =>
    request('/learning-path/generate', {
      method: 'POST',
      body: JSON.stringify(roleId ? { userId, roleId } : { userId }),
    }),

  getLearningPath: (userId, roleId = null) => {
    const query = roleId ? `?roleId=${encodeURIComponent(roleId)}` : '';
    return request(`/learning-path/${encodeURIComponent(userId)}${query}`);
  },

  getAllLearningPaths: (userId) =>
    request(`/learning-path/${encodeURIComponent(userId)}/all`),

  // Modules
  getModule: (moduleId) =>
    request(`/modules/${encodeURIComponent(moduleId)}`),

  regenerateModule: (moduleId) =>
    request(`/modules/${encodeURIComponent(moduleId)}/regenerate`, { method: 'POST' }),

  getModuleChat: (moduleId) =>
    request(`/modules/${encodeURIComponent(moduleId)}/chat`),

  sendModuleChat: (moduleId, message) =>
    request(`/modules/${encodeURIComponent(moduleId)}/chat`, {
      method: 'POST',
      body: JSON.stringify({ message }),
    }),

  completeModule: (moduleId, userId, exerciseAnswerIndex, timeSpentSeconds) =>
    request(`/modules/${encodeURIComponent(moduleId)}/complete`, {
      method: 'POST',
      body: JSON.stringify({ userId, exerciseAnswerIndex, timeSpentSeconds }),
    }),

  // Checkpoints
  generateCheckpoint: (userId, competency) =>
    request('/checkpoint/generate', {
      method: 'POST',
      body: JSON.stringify({ userId, competency }),
    }),

  submitCheckpoint: (submission) =>
    request('/checkpoint/submit', {
      method: 'POST',
      body: JSON.stringify(submission),
    }),

  // Dashboard
  getDashboard: (userId, roleId = null) => {
    const query = roleId ? `?roleId=${encodeURIComponent(roleId)}` : '';
    return request(`/dashboard/${encodeURIComponent(userId)}${query}`);
  },
};
