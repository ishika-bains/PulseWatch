import { ApiError, api } from './api.js';
import {
    renderDetailCharts,
    renderOverviewIncidentChart,
    renderOverviewLatencyChart,
    renderOverviewUptimeChart
} from './charts.js';

const state = {
    activeView: 'overview',
    monitors: [],
    incidents: [],
    systemStatus: null,
    selectedMonitorId: null,
    incidentFilter: 'ALL',
    monitorSearch: '',
    monitorEnabledFilter: 'all',
    monitorStatusFilter: 'all',
    pendingDeleteMonitor: null,
    autoRefreshTimer: null
};

const VIEW_META = {
    'overview': {
        title: 'Overview',
        subtitle: 'Real-time availability, response latency, and incident telemetry'
    },
    'monitors': {
        title: 'Monitors',
        subtitle: 'Manage website and API endpoints, check intervals, and failure thresholds'
    },
    'monitor-detail': {
        title: 'Monitor Details',
        subtitle: 'Endpoint latency trends, uptime analytics, and historical check logs'
    },
    'incidents': {
        title: 'Incidents',
        subtitle: 'Track active outages, recovery timestamps, and downtime durations'
    }
};

document.addEventListener('DOMContentLoaded', () => {
    bindEvents();
    refreshAllData({ showLoading: true });
    startAutoRefresh();
});

function bindEvents() {
    // Sidebar navigation
    document.querySelectorAll('.nav-item[data-view]').forEach(btn => {
        btn.addEventListener('click', () => {
            switchView(btn.dataset.view);
            closeMobileSidebar();
        });
    });

    document.querySelectorAll('[data-goto]').forEach(btn => {
        btn.addEventListener('click', () => switchView(btn.dataset.goto));
    });

    document.querySelectorAll('[data-open-add="true"]').forEach(btn => {
        btn.addEventListener('click', () => openMonitorModal());
    });

    // Mobile sidebar
    document.getElementById('mobileMenuBtn').addEventListener('click', openMobileSidebar);
    document.getElementById('sidebarBackdrop').addEventListener('click', closeMobileSidebar);

    // Topbar controls
    document.getElementById('refreshBtn').addEventListener('click', () => refreshAllData({ showLoading: false }));
    document.getElementById('autoRefreshToggle').addEventListener('change', (e) => {
        if (e.target.checked) {
            startAutoRefresh();
        } else {
            stopAutoRefresh();
        }
    });
    document.getElementById('openAddMonitorBtn').addEventListener('click', () => openMonitorModal());
    document.getElementById('dismissErrorBtn').addEventListener('click', () => {
        document.getElementById('globalErrorBanner').hidden = true;
    });

    // Monitor filters
    document.getElementById('monitorSearchInput').addEventListener('input', (e) => {
        state.monitorSearch = e.target.value.trim().toLowerCase();
        renderMonitorsTable();
    });
    document.getElementById('monitorEnabledFilter').addEventListener('change', (e) => {
        state.monitorEnabledFilter = e.target.value;
        renderMonitorsTable();
    });
    document.getElementById('monitorStatusFilter').addEventListener('change', (e) => {
        state.monitorStatusFilter = e.target.value;
        renderMonitorsTable();
    });

    // Monitor detail controls
    document.getElementById('backToMonitorsBtn').addEventListener('click', () => switchView('monitors'));
    document.getElementById('detailMonitorSelect').addEventListener('change', (e) => {
        const id = Number(e.target.value);
        if (id) {
            state.selectedMonitorId = id;
            loadSelectedMonitorDetail();
        }
    });

    // Incident filters
    document.querySelectorAll('[data-incident-filter]').forEach(btn => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('[data-incident-filter]').forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
            state.incidentFilter = btn.dataset.incidentFilter;
            renderIncidentsView();
        });
    });

    // Monitor modal
    document.getElementById('closeMonitorModalBtn').addEventListener('click', closeMonitorModal);
    document.getElementById('cancelMonitorModalBtn').addEventListener('click', closeMonitorModal);
    document.getElementById('monitorForm').addEventListener('submit', handleMonitorFormSubmit);

    // Delete modal
    document.getElementById('closeDeleteModalBtn').addEventListener('click', closeDeleteModal);
    document.getElementById('cancelDeleteBtn').addEventListener('click', closeDeleteModal);
    document.getElementById('confirmDeleteBtn').addEventListener('click', handleConfirmDelete);

    // Close modals with Escape key
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') {
            closeMonitorModal();
            closeDeleteModal();
            closeMobileSidebar();
        }
    });
}

function openMobileSidebar() {
    document.getElementById('sidebar').classList.add('open');
    document.getElementById('sidebarBackdrop').hidden = false;
}

function closeMobileSidebar() {
    document.getElementById('sidebar').classList.remove('open');
    document.getElementById('sidebarBackdrop').hidden = true;
}

function startAutoRefresh() {
    stopAutoRefresh();
    state.autoRefreshTimer = window.setInterval(() => {
        const modalOpen = !document.getElementById('monitorModal').hidden
            || !document.getElementById('deleteModal').hidden;
        if (!modalOpen) {
            refreshAllData({ showLoading: false });
        }
    }, 10000);
}

function stopAutoRefresh() {
    if (state.autoRefreshTimer) {
        clearInterval(state.autoRefreshTimer);
        state.autoRefreshTimer = null;
    }
}

export function switchView(viewName, monitorId = null) {
    if (monitorId !== null) {
        state.selectedMonitorId = monitorId;
    }
    state.activeView = viewName;

    document.querySelectorAll('.nav-item[data-view]').forEach(btn => {
        btn.classList.toggle('active', btn.dataset.view === viewName);
    });

    document.querySelectorAll('.view-section').forEach(section => {
        section.hidden = section.id !== `view-${viewName}`;
    });

    const meta = VIEW_META[viewName] || VIEW_META.overview;
    document.getElementById('pageTitle').textContent = meta.title;
    document.getElementById('pageSubtitle').textContent = meta.subtitle;

    if (viewName === 'monitor-detail') {
        loadSelectedMonitorDetail();
    } else if (viewName === 'incidents') {
        renderIncidentsView();
    } else if (viewName === 'monitors') {
        renderMonitorsTable();
    } else {
        renderOverview();
    }
}

async function refreshAllData({ showLoading = false } = {}) {
    if (showLoading) {
        setContainerLoading('overviewMonitorsContainer', 'Loading monitored endpoints...');
        setContainerLoading('overviewIncidentsContainer', 'Loading recent incidents...');
        setContainerLoading('monitorsTableContainer', 'Loading monitors...');
        setContainerLoading('incidentsTableContainer', 'Loading incidents...');
    }

    try {
        const [systemStatus, monitors, incidents] = await Promise.all([
            api.getSystemStatus(),
            api.listMonitors(),
            api.listIncidents(null, 100)
        ]);

        state.systemStatus = systemStatus;
        state.monitors = monitors;
        state.incidents = incidents;

        if (!state.selectedMonitorId || !monitors.some(m => m.id === state.selectedMonitorId)) {
            state.selectedMonitorId = monitors.length > 0 ? monitors[0].id : null;
        }

        document.getElementById('globalErrorBanner').hidden = true;
        updateNavigationAndSidebar();
        populateDetailSelector();

        document.getElementById('lastUpdatedLabel').textContent =
            `Synced ${new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })}`;

        await renderOverview();
        renderMonitorsTable();
        renderIncidentsView();

        if (state.activeView === 'monitor-detail') {
            await loadSelectedMonitorDetail();
        }
    } catch (err) {
        showGlobalError(err.message || 'Could not reach PulseWatch backend API');
        document.getElementById('sidebarEngineStatus').textContent = 'Unavailable';
    }
}

function updateNavigationAndSidebar() {
    document.getElementById('navMonitorCount').textContent = state.monitors.length;
    const openCount = state.systemStatus ? state.systemStatus.openIncidents : 0;
    const openBadge = document.getElementById('navOpenIncidentCount');
    openBadge.textContent = openCount;
    openBadge.hidden = openCount === 0;

    if (state.systemStatus) {
        document.getElementById('sidebarEngineStatus').textContent =
            `${state.systemStatus.status} · Java ${state.systemStatus.javaVersion.split('+')[0]}`;
    }
}

async function renderOverview() {
    const s = state.systemStatus;
    if (s) {
        document.getElementById('kpiTotalMonitors').textContent = s.totalMonitors;
        document.getElementById('kpiEnabledSub').textContent = `${s.enabledMonitors} enabled`;
        document.getElementById('kpiUpMonitors').textContent = s.upMonitors;
        document.getElementById('kpiDownMonitors').textContent = s.downMonitors;
        document.getElementById('kpiUnknownSub').textContent = `${s.unknownMonitors} unknown`;
        document.getElementById('kpiOverallUptime').textContent = `${formatNumber(s.overallUptimePercentage)}%`;
        document.getElementById('kpiAvgResponse').textContent = `${formatNumber(s.averageResponseTimeMs)} ms`;
        document.getElementById('kpiOpenIncidentsSub').textContent = `${s.openIncidents} open incident${s.openIncidents === 1 ? '' : 's'}`;
    }

    renderOverviewIncidentsTable();
    renderOverviewMonitorsTable();
    renderOverviewIncidentChart(state.incidents);

    // Fetch real history & stats for active monitors to populate Overview Chart.js analytics
    if (state.monitors.length === 0) {
        renderOverviewLatencyChart([]);
        renderOverviewUptimeChart([]);
        return;
    }

    try {
        const topMonitors = state.monitors.slice(0, 5);
        const [histories, statsList] = await Promise.all([
            Promise.all(topMonitors.map(m => api.getMonitorHistory(m.id, 20).then(history => ({ monitor: m, history })))),
            Promise.all(state.monitors.map(m => api.getMonitorStats(m.id)))
        ]);
        renderOverviewLatencyChart(histories);
        renderOverviewUptimeChart(statsList);
    } catch {
        // Overview tables remain visible even if a secondary chart fetch fails
    }
}

function renderOverviewIncidentsTable() {
    const container = document.getElementById('overviewIncidentsContainer');
    const recent = state.incidents.slice(0, 5);
    if (recent.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h3>No incidents recorded</h3>
                <p>All monitored endpoints have remained within their failure thresholds.</p>
            </div>`;
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Monitor</th>
                    <th>Status</th>
                    <th>Started</th>
                    <th>Duration</th>
                </tr>
            </thead>
            <tbody>
                ${recent.map(inc => `
                    <tr>
                        <td><button class="link-btn js-open-detail" data-id="${inc.monitorId}" type="button">${escapeHtml(inc.monitorName)}</button></td>
                        <td>${renderIncidentBadge(inc.status)}</td>
                        <td class="mono">${formatTimestamp(inc.startedAt)}</td>
                        <td class="mono">${formatDuration(inc.durationSeconds)}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;
    bindMonitorDetailLinks(container);
}

function renderOverviewMonitorsTable() {
    const container = document.getElementById('overviewMonitorsContainer');
    if (state.monitors.length === 0) {
        container.innerHTML = renderNoMonitorsEmptyState();
        bindEmptyAddButton(container);
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Monitor</th>
                    <th>Status</th>
                    <th>State</th>
                    <th>Latency</th>
                    <th>HTTP</th>
                    <th>Last Checked</th>
                </tr>
            </thead>
            <tbody>
                ${state.monitors.slice(0, 8).map(m => `
                    <tr>
                        <td>
                            <button class="link-btn js-open-detail" data-id="${m.id}" type="button">${escapeHtml(m.name)}</button>
                            <div><a class="url-link" href="${escapeHtml(m.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(m.url)}</a></div>
                        </td>
                        <td>${renderStatusBadge(m.status)}</td>
                        <td>${m.enabled ? '<span class="badge badge-up">Enabled</span>' : '<span class="badge badge-paused">Paused</span>'}</td>
                        <td class="mono">${m.lastResponseTimeMs != null ? `${m.lastResponseTimeMs} ms` : '–'}</td>
                        <td class="mono">${m.lastHttpStatus != null ? m.lastHttpStatus : '–'}</td>
                        <td class="mono">${m.lastCheckedAt ? formatTimestamp(m.lastCheckedAt) : 'Pending'}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;
    bindMonitorDetailLinks(container);
}

function renderMonitorsTable() {
    const container = document.getElementById('monitorsTableContainer');
    if (state.monitors.length === 0) {
        container.innerHTML = renderNoMonitorsEmptyState();
        bindEmptyAddButton(container);
        return;
    }

    const filtered = state.monitors.filter(m => {
        const matchesSearch = !state.monitorSearch
            || m.name.toLowerCase().includes(state.monitorSearch)
            || m.url.toLowerCase().includes(state.monitorSearch);
        const matchesEnabled = state.monitorEnabledFilter === 'all'
            || (state.monitorEnabledFilter === 'enabled' && m.enabled)
            || (state.monitorEnabledFilter === 'disabled' && !m.enabled);
        const matchesStatus = state.monitorStatusFilter === 'all' || m.status === state.monitorStatusFilter;
        return matchesSearch && matchesEnabled && matchesStatus;
    });

    if (filtered.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h3>No matching monitors</h3>
                <p>Try adjusting your search query or status filters.</p>
            </div>`;
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Endpoint</th>
                    <th>Status</th>
                    <th>Monitoring</th>
                    <th>Latency / HTTP</th>
                    <th>Config</th>
                    <th>Last Checked</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody>
                ${filtered.map(m => `
                    <tr>
                        <td>
                            <button class="link-btn js-open-detail" data-id="${m.id}" type="button">${escapeHtml(m.name)}</button>
                            <div><a class="url-link" href="${escapeHtml(m.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(m.url)}</a></div>
                        </td>
                        <td>
                            ${renderStatusBadge(m.status)}
                            ${m.consecutiveFailures > 0 ? `<div class="form-hint">${m.consecutiveFailures}/${m.failureThreshold} failures</div>` : ''}
                        </td>
                        <td>
                            <button class="btn btn-secondary btn-sm js-toggle-enabled" data-id="${m.id}" data-enabled="${m.enabled}" type="button">
                                ${m.enabled ? 'Enabled (Pause)' : 'Paused (Resume)'}
                            </button>
                        </td>
                        <td class="mono">
                            ${m.lastResponseTimeMs != null ? `${m.lastResponseTimeMs} ms` : '–'}
                            <div class="form-hint">${m.lastHttpStatus != null ? `HTTP ${m.lastHttpStatus}` : (m.lastError ? escapeHtml(m.lastError) : 'No check yet')}</div>
                        </td>
                        <td class="mono">
                            ${m.checkIntervalSeconds}s / ${m.timeoutSeconds}s / ${m.failureThreshold}x
                        </td>
                        <td class="mono">${m.lastCheckedAt ? formatTimestamp(m.lastCheckedAt) : 'Pending'}</td>
                        <td>
                            <div class="action-group">
                                <button class="btn btn-secondary btn-sm js-open-detail" data-id="${m.id}" type="button">Details</button>
                                <button class="btn btn-primary btn-sm js-check-now" data-id="${m.id}" type="button">Check Now</button>
                                <button class="btn btn-secondary btn-sm js-edit-monitor" data-id="${m.id}" type="button">Edit</button>
                                <button class="btn btn-danger btn-sm js-delete-monitor" data-id="${m.id}" type="button">Delete</button>
                            </div>
                        </td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;

    bindMonitorDetailLinks(container);

    container.querySelectorAll('.js-check-now').forEach(btn => {
        btn.addEventListener('click', () => handleTriggerCheck(Number(btn.dataset.id), btn));
    });
    container.querySelectorAll('.js-toggle-enabled').forEach(btn => {
        btn.addEventListener('click', () => handleToggleMonitor(Number(btn.dataset.id), btn.dataset.enabled === 'true'));
    });
    container.querySelectorAll('.js-edit-monitor').forEach(btn => {
        btn.addEventListener('click', () => {
            const monitor = state.monitors.find(m => m.id === Number(btn.dataset.id));
            if (monitor) openMonitorModal(monitor);
        });
    });
    container.querySelectorAll('.js-delete-monitor').forEach(btn => {
        btn.addEventListener('click', () => {
            const monitor = state.monitors.find(m => m.id === Number(btn.dataset.id));
            if (monitor) openDeleteModal(monitor);
        });
    });
}

function populateDetailSelector() {
    const select = document.getElementById('detailMonitorSelect');
    if (state.monitors.length === 0) {
        select.innerHTML = '<option value="">No monitors available</option>';
        select.disabled = true;
        return;
    }
    select.disabled = false;
    select.innerHTML = state.monitors.map(m =>
        `<option value="${m.id}" ${m.id === state.selectedMonitorId ? 'selected' : ''}>${escapeHtml(m.name)} (${m.status})</option>`
    ).join('');
}

async function loadSelectedMonitorDetail() {
    const emptyEl = document.getElementById('detailEmptyState');
    const contentEl = document.getElementById('detailContent');
    const titleMetaEl = document.getElementById('detailTitleMeta');
    const actionsEl = document.getElementById('detailActions');

    if (!state.selectedMonitorId) {
        emptyEl.hidden = false;
        contentEl.hidden = true;
        titleMetaEl.innerHTML = '';
        actionsEl.innerHTML = '';
        return;
    }

    emptyEl.hidden = true;
    contentEl.hidden = false;
    populateDetailSelector();

    try {
        const id = state.selectedMonitorId;
        const [monitor, stats, history, incidents] = await Promise.all([
            api.getMonitor(id),
            api.getMonitorStats(id),
            api.getMonitorHistory(id, 40),
            api.listMonitorIncidents(id, 30)
        ]);

        titleMetaEl.innerHTML = `
            ${renderStatusBadge(monitor.status)}
            <a class="url-link" href="${escapeHtml(monitor.url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(monitor.url)}</a>
        `;

        actionsEl.innerHTML = `
            <button id="detailCheckNowBtn" class="btn btn-primary btn-sm" type="button">Check Now</button>
            <button id="detailEditBtn" class="btn btn-secondary btn-sm" type="button">Edit Monitor</button>
        `;
        document.getElementById('detailCheckNowBtn').addEventListener('click', (e) => handleTriggerCheck(monitor.id, e.currentTarget));
        document.getElementById('detailEditBtn').addEventListener('click', () => openMonitorModal(monitor));

        document.getElementById('detailUptime').textContent = `${formatNumber(stats.uptimePercentage)}%`;
        document.getElementById('detailChecksRatio').textContent = `${stats.successfulChecks} of ${stats.totalChecks} checks passed`;
        document.getElementById('detailAvgLatency').textContent = `${formatNumber(stats.averageResponseTimeMs)} ms`;
        document.getElementById('detailMinMaxLatency').textContent =
            `Min ${stats.minResponseTimeMs ?? '–'} ms / Max ${stats.maxResponseTimeMs ?? '–'} ms`;
        document.getElementById('detailLastLatency').textContent =
            monitor.lastResponseTimeMs != null ? `${monitor.lastResponseTimeMs} ms` : '– ms';
        document.getElementById('detailHttpStatus').textContent =
            monitor.lastHttpStatus != null ? `HTTP ${monitor.lastHttpStatus}` : (monitor.lastError ? monitor.lastError : 'No check yet');
        document.getElementById('detailSuccessFail').textContent = `${stats.successfulChecks} / ${stats.failedChecks}`;
        document.getElementById('detailLastChecked').textContent =
            `Last checked: ${monitor.lastCheckedAt ? formatTimestamp(monitor.lastCheckedAt) : 'Pending'}`;

        renderDetailCharts(history, stats);
        renderDetailIncidentsTable(incidents);
        renderDetailHistoryTable(history);
    } catch (err) {
        showToast(err.message || 'Failed to load monitor details', 'error');
    }
}

function renderDetailIncidentsTable(incidents) {
    const container = document.getElementById('detailIncidentsContainer');
    if (!incidents || incidents.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h3>No incidents for this monitor</h3>
                <p>No consecutive failures have triggered an outage.</p>
            </div>`;
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Status</th>
                    <th>Started</th>
                    <th>Recovered</th>
                    <th>Duration</th>
                    <th>Reason</th>
                </tr>
            </thead>
            <tbody>
                ${incidents.map(inc => `
                    <tr>
                        <td>${renderIncidentBadge(inc.status)}</td>
                        <td class="mono">${formatTimestamp(inc.startedAt)}</td>
                        <td class="mono">${inc.resolvedAt ? formatTimestamp(inc.resolvedAt) : 'Ongoing'}</td>
                        <td class="mono">${formatDuration(inc.durationSeconds)}</td>
                        <td>${escapeHtml(inc.failureReason || '–')}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;
}

function renderDetailHistoryTable(history) {
    const container = document.getElementById('detailHistoryContainer');
    if (!history || history.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h3>No check history yet</h3>
                <p>Click "Check Now" above or wait for the next scheduled check interval.</p>
            </div>`;
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Timestamp</th>
                    <th>Result</th>
                    <th>HTTP Status</th>
                    <th>Response Time</th>
                    <th>Details</th>
                </tr>
            </thead>
            <tbody>
                ${history.map(item => `
                    <tr>
                        <td class="mono">${formatTimestamp(item.checkedAt)}</td>
                        <td>${item.success ? '<span class="badge badge-up">PASS</span>' : '<span class="badge badge-down">FAIL</span>'}</td>
                        <td class="mono">${item.httpStatus != null ? item.httpStatus : '–'}</td>
                        <td class="mono">${item.responseTimeMs} ms</td>
                        <td>${escapeHtml(item.errorMessage || (item.success ? 'OK' : 'Check failed'))}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;
}

function renderIncidentsView() {
    const openIncidents = state.incidents.filter(i => i.status === 'OPEN');
    const resolvedIncidents = state.incidents.filter(i => i.status === 'RESOLVED');
    const totalDowntimeSeconds = state.incidents.reduce((sum, i) => sum + (i.durationSeconds || 0), 0);

    document.getElementById('incOpenCount').textContent = openIncidents.length;
    document.getElementById('incResolvedCount').textContent = resolvedIncidents.length;
    document.getElementById('incTotalDowntime').textContent = formatDuration(totalDowntimeSeconds);

    const container = document.getElementById('incidentsTableContainer');
    const filtered = state.incidentFilter === 'ALL'
        ? state.incidents
        : state.incidents.filter(i => i.status === state.incidentFilter);

    if (filtered.length === 0) {
        container.innerHTML = `
            <div class="empty-state">
                <h3>No ${state.incidentFilter === 'ALL' ? '' : state.incidentFilter.toLowerCase() + ' '}incidents found</h3>
                <p>Incidents are recorded automatically when a monitor reaches its failure threshold.</p>
            </div>`;
        return;
    }

    container.innerHTML = `
        <table>
            <thead>
                <tr>
                    <th>Status</th>
                    <th>Affected Monitor</th>
                    <th>Started At</th>
                    <th>Recovery Time</th>
                    <th>Downtime</th>
                    <th>Failure Reason</th>
                </tr>
            </thead>
            <tbody>
                ${filtered.map(inc => `
                    <tr>
                        <td>${renderIncidentBadge(inc.status)}</td>
                        <td>
                            <button class="link-btn js-open-detail" data-id="${inc.monitorId}" type="button">${escapeHtml(inc.monitorName)}</button>
                            <div><a class="url-link" href="${escapeHtml(inc.monitorUrl)}" target="_blank" rel="noopener noreferrer">${escapeHtml(inc.monitorUrl)}</a></div>
                        </td>
                        <td class="mono">${formatTimestamp(inc.startedAt)}</td>
                        <td class="mono">${inc.resolvedAt ? formatTimestamp(inc.resolvedAt) : 'Ongoing'}</td>
                        <td class="mono">${formatDuration(inc.durationSeconds)}</td>
                        <td>${escapeHtml(inc.failureReason || '–')}</td>
                    </tr>
                `).join('')}
            </tbody>
        </table>`;
    bindMonitorDetailLinks(container);
}

// Actions
async function handleTriggerCheck(monitorId, buttonEl) {
    const originalText = buttonEl.textContent;
    buttonEl.disabled = true;
    buttonEl.textContent = 'Checking...';
    try {
        const result = await api.triggerCheck(monitorId);
        const statusMsg = result.success
            ? `Check passed (${result.httpStatus} in ${result.responseTimeMs} ms)`
            : `Check failed (${result.errorMessage || 'Error'})`;
        showToast(statusMsg, result.success ? 'success' : 'error');
        await refreshAllData({ showLoading: false });
    } catch (err) {
        showToast(err.message || 'Health check execution failed', 'error');
    } finally {
        if (buttonEl && buttonEl.isConnected) {
            buttonEl.disabled = false;
            buttonEl.textContent = originalText;
        }
    }
}

async function handleToggleMonitor(monitorId, currentlyEnabled) {
    try {
        await api.setMonitorEnabled(monitorId, !currentlyEnabled);
        showToast(!currentlyEnabled ? 'Monitoring resumed' : 'Monitoring paused', 'info');
        await refreshAllData({ showLoading: false });
    } catch (err) {
        showToast(err.message || 'Could not update monitor state', 'error');
    }
}

// Modal: Add / Edit
function openMonitorModal(monitor = null) {
    clearFormErrors();
    const isEdit = Boolean(monitor);
    document.getElementById('monitorModalTitle').textContent = isEdit ? 'Edit Monitor' : 'Add Monitor';
    document.getElementById('saveMonitorBtn').textContent = isEdit ? 'Update Monitor' : 'Create Monitor';

    document.getElementById('monitorIdField').value = isEdit ? monitor.id : '';
    document.getElementById('monitorNameField').value = isEdit ? monitor.name : '';
    document.getElementById('monitorUrlField').value = isEdit ? monitor.url : '';
    document.getElementById('monitorIntervalField').value = isEdit ? monitor.checkIntervalSeconds : 60;
    document.getElementById('monitorTimeoutField').value = isEdit ? monitor.timeoutSeconds : 5;
    document.getElementById('monitorThresholdField').value = isEdit ? monitor.failureThreshold : 3;
    document.getElementById('monitorEnabledField').checked = isEdit ? monitor.enabled : true;

    document.getElementById('monitorModal').hidden = false;
    document.getElementById('monitorNameField').focus();
}

function closeMonitorModal() {
    document.getElementById('monitorModal').hidden = true;
}

function clearFormErrors() {
    ['monitorNameError', 'monitorUrlError', 'monitorIntervalError', 'monitorTimeoutError', 'monitorThresholdError']
        .forEach(id => { document.getElementById(id).textContent = ''; });
    const formError = document.getElementById('monitorFormError');
    formError.hidden = true;
    formError.textContent = '';
}

function validateMonitorForm() {
    clearFormErrors();
    let valid = true;

    const name = document.getElementById('monitorNameField').value.trim();
    const url = document.getElementById('monitorUrlField').value.trim();
    const interval = Number(document.getElementById('monitorIntervalField').value);
    const timeout = Number(document.getElementById('monitorTimeoutField').value);
    const threshold = Number(document.getElementById('monitorThresholdField').value);

    if (!name) {
        document.getElementById('monitorNameError').textContent = 'Monitor name is required.';
        valid = false;
    }
    try {
        const parsed = new URL(url);
        if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
            document.getElementById('monitorUrlError').textContent = 'URL must start with http:// or https://.';
            valid = false;
        }
    } catch {
        document.getElementById('monitorUrlError').textContent = 'Enter a valid http:// or https:// URL.';
        valid = false;
    }

    if (!Number.isInteger(interval) || interval < 5 || interval > 86400) {
        document.getElementById('monitorIntervalError').textContent = 'Interval must be 5–86400s.';
        valid = false;
    }
    if (!Number.isInteger(timeout) || timeout < 1 || timeout > 60) {
        document.getElementById('monitorTimeoutError').textContent = 'Timeout must be 1–60s.';
        valid = false;
    }
    if (!Number.isInteger(threshold) || threshold < 1 || threshold > 20) {
        document.getElementById('monitorThresholdError').textContent = 'Threshold must be 1–20.';
        valid = false;
    }

    return valid ? { name, url, checkIntervalSeconds: interval, timeoutSeconds: timeout, failureThreshold: threshold } : null;
}

async function handleMonitorFormSubmit(e) {
    e.preventDefault();
    const payload = validateMonitorForm();
    if (!payload) return;

    payload.enabled = document.getElementById('monitorEnabledField').checked;
    const idValue = document.getElementById('monitorIdField').value;
    const saveBtn = document.getElementById('saveMonitorBtn');
    saveBtn.disabled = true;

    try {
        if (idValue) {
            await api.updateMonitor(Number(idValue), payload);
            showToast('Monitor updated successfully', 'success');
        } else {
            const created = await api.createMonitor(payload);
            state.selectedMonitorId = created.id;
            showToast('Monitor added successfully', 'success');
        }
        closeMonitorModal();
        await refreshAllData({ showLoading: false });
    } catch (err) {
        if (err instanceof ApiError && err.validationErrors) {
            const fieldMap = {
                name: 'monitorNameError',
                url: 'monitorUrlError',
                checkIntervalSeconds: 'monitorIntervalError',
                timeoutSeconds: 'monitorTimeoutError',
                failureThreshold: 'monitorThresholdError'
            };
            Object.entries(err.validationErrors).forEach(([field, msg]) => {
                if (fieldMap[field]) {
                    document.getElementById(fieldMap[field]).textContent = msg;
                }
            });
        }
        const formError = document.getElementById('monitorFormError');
        formError.textContent = err.message || 'Unable to save monitor.';
        formError.hidden = false;
    } finally {
        saveBtn.disabled = false;
    }
}

// Modal: Delete Confirmation
function openDeleteModal(monitor) {
    state.pendingDeleteMonitor = monitor;
    document.getElementById('deleteMonitorName').textContent = monitor.name;
    document.getElementById('deleteModal').hidden = false;
}

function closeDeleteModal() {
    state.pendingDeleteMonitor = null;
    document.getElementById('deleteModal').hidden = true;
}

async function handleConfirmDelete() {
    if (!state.pendingDeleteMonitor) return;
    const target = state.pendingDeleteMonitor;
    const btn = document.getElementById('confirmDeleteBtn');
    btn.disabled = true;
    try {
        await api.deleteMonitor(target.id);
        closeDeleteModal();
        showToast(`Deleted monitor "${target.name}"`, 'success');
        await refreshAllData({ showLoading: false });
    } catch (err) {
        showToast(err.message || 'Failed to delete monitor', 'error');
    } finally {
        btn.disabled = false;
    }
}

// Helpers
function bindMonitorDetailLinks(root) {
    root.querySelectorAll('.js-open-detail').forEach(btn => {
        btn.addEventListener('click', () => switchView('monitor-detail', Number(btn.dataset.id)));
    });
}

function bindEmptyAddButton(root) {
    root.querySelectorAll('[data-open-add="true"]').forEach(btn => {
        btn.addEventListener('click', () => openMonitorModal());
    });
}

function renderNoMonitorsEmptyState() {
    return `
        <div class="empty-state">
            <h3>No monitors configured yet</h3>
            <p>Add a website or REST API endpoint to start tracking uptime, latency, and downtime incidents.</p>
            <button class="btn btn-primary" data-open-add="true" type="button">Add Your First Monitor</button>
        </div>`;
}

function setContainerLoading(containerId, text) {
    const el = document.getElementById(containerId);
    if (el) {
        el.innerHTML = `<div class="loading-state"><span class="spinner"></span><span>${escapeHtml(text)}</span></div>`;
    }
}

function showGlobalError(message) {
    document.getElementById('globalErrorText').textContent = message;
    document.getElementById('globalErrorBanner').hidden = false;
}

function showToast(message, type = 'info') {
    const container = document.getElementById('toastContainer');
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    window.setTimeout(() => {
        toast.remove();
    }, 3800);
}

function renderStatusBadge(status) {
    const map = {
        UP: 'badge-up',
        DOWN: 'badge-down',
        UNKNOWN: 'badge-unknown'
    };
    return `<span class="badge ${map[status] || 'badge-unknown'}">${escapeHtml(status)}</span>`;
}

function renderIncidentBadge(status) {
    const cls = status === 'OPEN' ? 'badge-open' : 'badge-resolved';
    return `<span class="badge ${cls}">${escapeHtml(status)}</span>`;
}

function formatTimestamp(isoString) {
    if (!isoString) return '–';
    return new Date(isoString).toLocaleString([], {
        month: 'short',
        day: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit'
    });
}

function formatDuration(totalSeconds) {
    const secs = Math.max(0, Math.floor(Number(totalSeconds) || 0));
    if (secs < 60) return `${secs}s`;
    const mins = Math.floor(secs / 60);
    const remSecs = secs % 60;
    if (mins < 60) return `${mins}m ${remSecs}s`;
    const hours = Math.floor(mins / 60);
    const remMins = mins % 60;
    return `${hours}h ${remMins}m`;
}

function formatNumber(val) {
    return Number(val || 0).toFixed(2).replace(/\.00$/, '');
}

function escapeHtml(text) {
    return String(text ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}
