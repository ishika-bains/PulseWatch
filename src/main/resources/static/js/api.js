/**
 * Structured error thrown when a REST API call fails.
 */
export class ApiError extends Error {
    constructor(message, status, validationErrors = {}) {
        super(message);
        this.name = 'ApiError';
        this.status = status;
        this.validationErrors = validationErrors;
    }
}

async function request(path, options = {}) {
    const config = {
        headers: {
            'Accept': 'application/json',
            ...(options.body ? { 'Content-Type': 'application/json' } : {}),
            ...(options.headers || {})
        },
        ...options
    };

    const response = await fetch(path, config);

    if (response.status === 204) {
        return null;
    }

    const contentType = response.headers.get('content-type') || '';
    const isJson = contentType.includes('application/json');
    const payload = isJson ? await response.json() : await response.text();

    if (!response.ok) {
        const message = (isJson && payload && payload.message)
            ? payload.message
            : `Request failed with HTTP ${response.status}`;
        const validationErrors = (isJson && payload && payload.validationErrors)
            ? payload.validationErrors
            : {};
        throw new ApiError(message, response.status, validationErrors);
    }

    return payload;
}

export const api = {
    getSystemStatus() {
        return request('/api/status');
    },

    listMonitors(enabled = null) {
        const query = enabled === null ? '' : `?enabled=${enabled}`;
        return request(`/api/monitors${query}`);
    },

    getMonitor(id) {
        return request(`/api/monitors/${id}`);
    },

    createMonitor(data) {
        return request('/api/monitors', {
            method: 'POST',
            body: JSON.stringify(data)
        });
    },

    updateMonitor(id, data) {
        return request(`/api/monitors/${id}`, {
            method: 'PUT',
            body: JSON.stringify(data)
        });
    },

    setMonitorEnabled(id, enabled) {
        return request(`/api/monitors/${id}/enabled`, {
            method: 'PATCH',
            body: JSON.stringify({ enabled })
        });
    },

    deleteMonitor(id) {
        return request(`/api/monitors/${id}`, {
            method: 'DELETE'
        });
    },

    triggerCheck(id) {
        return request(`/api/monitors/${id}/check`, {
            method: 'POST'
        });
    },

    getMonitorHistory(id, limit = 50) {
        return request(`/api/monitors/${id}/history?limit=${limit}`);
    },

    getMonitorStats(id) {
        return request(`/api/monitors/${id}/stats`);
    },

    listIncidents(status = null, limit = 100) {
        const params = new URLSearchParams({ limit: String(limit) });
        if (status && status !== 'ALL') {
            params.set('status', status);
        }
        return request(`/api/incidents?${params.toString()}`);
    },

    listMonitorIncidents(monitorId, limit = 50) {
        return request(`/api/monitors/${monitorId}/incidents?limit=${limit}`);
    }
};
