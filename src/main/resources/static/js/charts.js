const chartInstances = {};

const SERIES_COLORS = [
    '#4f46e5',
    '#2563eb',
    '#059669',
    '#d97706',
    '#0891b2'
];

function destroyChart(canvasId) {
    if (chartInstances[canvasId]) {
        chartInstances[canvasId].destroy();
        delete chartInstances[canvasId];
    }
}

function toggleEmpty(emptyElementId, isEmpty) {
    const el = document.getElementById(emptyElementId);
    if (el) {
        el.hidden = !isEmpty;
    }
}

function formatShortTime(isoString) {
    if (!isoString) return '';
    return new Date(isoString).toLocaleTimeString([], {
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit'
    });
}

function canRenderChart() {
    return typeof window.Chart !== 'undefined';
}

export function renderOverviewLatencyChart(seriesList) {
    const canvasId = 'overviewLatencyChart';
    const nonEmpty = seriesList.filter(s => s.history && s.history.length > 0);
    if (!canRenderChart() || nonEmpty.length === 0) {
        destroyChart(canvasId);
        toggleEmpty('overviewLatencyEmpty', true);
        return;
    }
    toggleEmpty('overviewLatencyEmpty', false);

    // Build a chronologically sorted timeline across all active series so points align accurately
    const allTimestamps = Array.from(new Set(
        nonEmpty.flatMap(entry => entry.history.map(item => item.checkedAt))
    )).sort((a, b) => new Date(a) - new Date(b)).slice(-25);

    const labels = allTimestamps.map(formatShortTime);

    const datasets = nonEmpty.slice(0, 5).map((entry, idx) => {
        const byTimestamp = new Map(entry.history.map(item => [item.checkedAt, item.responseTimeMs]));
        const points = allTimestamps.map(ts => (byTimestamp.has(ts) ? byTimestamp.get(ts) : null));
        const color = SERIES_COLORS[idx % SERIES_COLORS.length];
        return {
            label: entry.monitor.name,
            data: points,
            borderColor: color,
            backgroundColor: color + '1a',
            borderWidth: 2,
            tension: 0.3,
            pointRadius: 2.5,
            spanGaps: true
        };
    });

    destroyChart(canvasId);
    const ctx = document.getElementById(canvasId);
    chartInstances[canvasId] = new window.Chart(ctx, {
        type: 'line',
        data: { labels, datasets },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            animation: false,
            plugins: {
                legend: { position: 'bottom', labels: { boxWidth: 12, usePointStyle: true } }
            },
            scales: {
                y: {
                    beginAtZero: true,
                    title: { display: true, text: 'ms' },
                    grid: { color: '#f1f5f9' }
                },
                x: {
                    grid: { display: false }
                }
            }
        }
    });
}

export function renderOverviewUptimeChart(statsList) {
    const canvasId = 'overviewUptimeChart';
    const totals = statsList.reduce((acc, s) => {
        acc.success += s.successfulChecks || 0;
        acc.failed += s.failedChecks || 0;
        return acc;
    }, { success: 0, failed: 0 });

    if (!canRenderChart() || (totals.success === 0 && totals.failed === 0)) {
        destroyChart(canvasId);
        toggleEmpty('overviewUptimeEmpty', true);
        return;
    }
    toggleEmpty('overviewUptimeEmpty', false);

    destroyChart(canvasId);
    const ctx = document.getElementById(canvasId);
    chartInstances[canvasId] = new window.Chart(ctx, {
        type: 'doughnut',
        data: {
            labels: ['Successful Checks', 'Failed Checks'],
            datasets: [{
                data: [totals.success, totals.failed],
                backgroundColor: ['#059669', '#dc2626'],
                borderWidth: 0,
                hoverOffset: 4
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            animation: false,
            cutout: '66%',
            plugins: {
                legend: { position: 'bottom', labels: { boxWidth: 12, usePointStyle: true } }
            }
        }
    });
}

export function renderOverviewIncidentChart(incidents) {
    const canvasId = 'overviewIncidentChart';
    if (!canRenderChart() || !incidents || incidents.length === 0) {
        destroyChart(canvasId);
        toggleEmpty('overviewIncidentEmpty', true);
        return;
    }
    toggleEmpty('overviewIncidentEmpty', false);

    const recent = [...incidents].slice(0, 10).reverse();
    const labels = recent.map(inc => `${inc.monitorName} (${formatShortTime(inc.startedAt)})`);
    const durations = recent.map(inc => inc.durationSeconds);
    const colors = recent.map(inc => inc.status === 'OPEN' ? '#dc2626' : '#4f46e5');

    destroyChart(canvasId);
    const ctx = document.getElementById(canvasId);
    chartInstances[canvasId] = new window.Chart(ctx, {
        type: 'bar',
        data: {
            labels,
            datasets: [{
                label: 'Downtime (seconds)',
                data: durations,
                backgroundColor: colors,
                borderRadius: 6
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            animation: false,
            plugins: {
                legend: { display: false }
            },
            scales: {
                y: {
                    beginAtZero: true,
                    title: { display: true, text: 'Seconds' },
                    grid: { color: '#f1f5f9' }
                },
                x: {
                    grid: { display: false }
                }
            }
        }
    });
}

export function renderDetailCharts(history, stats) {
    const ordered = [...(history || [])].reverse();
    const hasHistory = ordered.length > 0;

    // 1. Response time line chart
    if (!canRenderChart() || !hasHistory) {
        destroyChart('detailLatencyChart');
        toggleEmpty('detailLatencyEmpty', true);
    } else {
        toggleEmpty('detailLatencyEmpty', false);
        destroyChart('detailLatencyChart');
        chartInstances['detailLatencyChart'] = new window.Chart(
            document.getElementById('detailLatencyChart'),
            {
                type: 'line',
                data: {
                    labels: ordered.map(item => formatShortTime(item.checkedAt)),
                    datasets: [{
                        label: 'Response Time (ms)',
                        data: ordered.map(item => item.responseTimeMs),
                        borderColor: '#4f46e5',
                        backgroundColor: 'rgba(79, 70, 229, 0.12)',
                        fill: true,
                        borderWidth: 2,
                        tension: 0.25,
                        pointBackgroundColor: ordered.map(item => item.success ? '#059669' : '#dc2626'),
                        pointRadius: 3.5
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    animation: false,
                    plugins: { legend: { display: false } },
                    scales: {
                        y: { beginAtZero: true, title: { display: true, text: 'ms' }, grid: { color: '#f1f5f9' } },
                        x: { grid: { display: false } }
                    }
                }
            }
        );
    }

    // 2. Success vs Failure doughnut
    const hasStats = stats && stats.totalChecks > 0;
    if (!canRenderChart() || !hasStats) {
        destroyChart('detailBreakdownChart');
        toggleEmpty('detailBreakdownEmpty', true);
    } else {
        toggleEmpty('detailBreakdownEmpty', false);
        destroyChart('detailBreakdownChart');
        chartInstances['detailBreakdownChart'] = new window.Chart(
            document.getElementById('detailBreakdownChart'),
            {
                type: 'doughnut',
                data: {
                    labels: ['Successful', 'Failed'],
                    datasets: [{
                        data: [stats.successfulChecks, stats.failedChecks],
                        backgroundColor: ['#059669', '#dc2626'],
                        borderWidth: 0
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    animation: false,
                    cutout: '66%',
                    plugins: {
                        legend: { position: 'bottom', labels: { boxWidth: 12, usePointStyle: true } }
                    }
                }
            }
        );
    }

    // 3. Uptime status over time
    if (!canRenderChart() || !hasHistory) {
        destroyChart('detailUptimeTrendChart');
        toggleEmpty('detailUptimeTrendEmpty', true);
    } else {
        toggleEmpty('detailUptimeTrendEmpty', false);
        destroyChart('detailUptimeTrendChart');
        chartInstances['detailUptimeTrendChart'] = new window.Chart(
            document.getElementById('detailUptimeTrendChart'),
            {
                type: 'bar',
                data: {
                    labels: ordered.map(item => formatShortTime(item.checkedAt)),
                    datasets: [{
                        label: 'Availability (%)',
                        data: ordered.map(item => item.success ? 100 : 0),
                        backgroundColor: ordered.map(item => item.success ? '#10b981' : '#ef4444'),
                        borderRadius: 4
                    }]
                },
                options: {
                    responsive: true,
                    maintainAspectRatio: false,
                    animation: false,
                    plugins: { legend: { display: false } },
                    scales: {
                        y: {
                            min: 0,
                            max: 100,
                            ticks: { callback: value => `${value}%` },
                            grid: { color: '#f1f5f9' }
                        },
                        x: { grid: { display: false } }
                    }
                }
            }
        );
    }
}
