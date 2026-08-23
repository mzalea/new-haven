#!/usr/bin/env python3

from __future__ import annotations

import argparse
import base64
import hashlib
import json
import os
import subprocess
import sys
import threading
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, NamedTuple


GH_REPO = "mzalea/new-haven"
PACK_HOST = "https://pack.mzalea.com"
BETA_CONTAINER = "new-haven-beta"
PROD_CONTAINER = "new-haven"
PROD_SSH_HOST = "mzalea-mc"
BLOCKS_PATH = Path.home() / ".local" / "state" / "new-haven" / "pipeline-blocks.json"
GITHUB_TIMEOUT = 8
HTTP_TIMEOUT = 5
CMD_TIMEOUT = 8
SSH_TIMEOUT = 8
PIPELINE_CONTROLS = {
    "ci": {"label": "CI", "required_labels": ["self-hosted", "nh-build"]},
    "deploy-beta": {"label": "Deploy Beta", "required_labels": ["self-hosted", "nh-beta"]},
    "publish-beta-client": {"label": "Publish Beta Client", "required_labels": ["self-hosted", "nh-beta"]},
    "deploy-prod": {"label": "Deploy Prod", "required_labels": ["self-hosted", "nh-prod"]},
    "publish-prod-client": {"label": "Publish Prod Client", "required_labels": ["self-hosted", "nh-prod"]},
}
BLOCK_WRITE_LOCK = threading.Lock()


HTML = """<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>New Haven Status</title>
  <style>
    :root {
      color-scheme: dark;
      --bg: #071016;
      --panel: #0d1922;
      --panel-raised: #12212c;
      --text: #edf4f5;
      --muted: #91a4ad;
      --faint: #61757f;
      --ok: #55d49b;
      --warn: #f1bc63;
      --fail: #ff7474;
      --unknown: #a3b2ba;
      --live: #78c7ff;
      --border: #203540;
      --link: #8fd2ff;
      font-family: "IBM Plex Sans", "Segoe UI", system-ui, sans-serif;
    }
    * { box-sizing: border-box; }
    body { margin: 0; min-height: 100vh; background: radial-gradient(circle at 50% -20%, #18303b 0, var(--bg) 42%); color: var(--text); }
    main { max-width: 1420px; margin: 0 auto; padding: 36px 28px 56px; }
    h1, h2, h3, p { margin-top: 0; }
    h1 { margin-bottom: 8px; font-size: clamp(30px, 4vw, 44px); letter-spacing: -0.04em; }
    h2 { margin-bottom: 0; font-size: 22px; }
    .eyebrow { margin-bottom: 8px; color: var(--live); font: 700 11px/1 ui-monospace, monospace; letter-spacing: .14em; text-transform: uppercase; }
    .page-head { display: flex; justify-content: space-between; gap: 24px; align-items: end; margin-bottom: 24px; }
    .summary { display: flex; gap: 10px; align-items: center; color: var(--muted); }
    .updated { color: var(--faint); font: 12px/1.5 ui-monospace, monospace; text-align: right; }
    .staleness { margin: 0 0 20px; padding: 12px 16px; border: 1px solid var(--fail); border-left-width: 4px; border-radius: 8px; background: rgba(255,116,116,.12); color: #ffb4a4; font: 600 13px/1.5 ui-monospace, monospace; }
    .staleness[hidden] { display: none; }
    body.stale .updated { color: var(--fail); }
    .mono { font-family: ui-monospace, SFMono-Regular, Consolas, monospace; }
    .badge { display: inline-flex; flex: none; align-items: center; min-height: 24px; padding: 3px 9px; border: 1px solid currentColor; border-radius: 999px; font: 700 10px/1 ui-monospace, monospace; letter-spacing: .06em; text-transform: uppercase; }
    .status-OK { background: rgba(85,212,155,.11); color: var(--ok); }
    .status-WAITING { background: rgba(120,199,255,.09); color: var(--live); }
    .status-WARN { background: rgba(241,188,99,.12); color: var(--warn); }
    .status-BLOCKED { background: rgba(255,116,116,.12); color: #ff9c72; }
    .status-FAIL { background: rgba(255,116,116,.12); color: var(--fail); }
    .status-UNKNOWN { background: rgba(163,178,186,.1); color: var(--unknown); }
    .status-LIVE { background: rgba(120,199,255,.12); color: var(--live); }
    a { color: var(--link); text-decoration: none; }
    a:hover { text-decoration: underline; }
    .attention { margin-bottom: 18px; padding: 18px 20px; border: 1px solid color-mix(in srgb, var(--warn) 35%, var(--border)); border-radius: 14px; background: rgba(241,188,99,.06); }
    .attention.all-clear { border-color: color-mix(in srgb, var(--ok) 35%, var(--border)); background: rgba(85,212,155,.05); }
    .attention-head { display: flex; justify-content: space-between; gap: 16px; align-items: center; }
    .attention-title { margin: 0; font-size: 16px; }
    .attention-list { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px 24px; margin: 14px 0 0; padding: 14px 0 0; border-top: 1px solid rgba(255,255,255,.07); list-style: none; }
    .attention-item { display: grid; grid-template-columns: auto minmax(100px, auto) 1fr; gap: 9px; align-items: baseline; color: var(--muted); font-size: 13px; }
    .attention-item strong { color: var(--text); }
    .runner-bar { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin: 0 0 18px; }
    .runner-label { margin-right: 4px; color: var(--muted); font-size: 12px; }
    .runner { display: inline-flex; gap: 7px; align-items: center; padding: 7px 10px; border: 1px solid var(--border); border-radius: 999px; background: var(--panel); font-size: 12px; }
    .runner-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--ok); }
    .runner.offline .runner-dot { background: var(--fail); }
    .runner.busy .runner-dot { background: var(--warn); }
    .runner-meta { color: var(--muted); }
    .control-bar { display: flex; justify-content: space-between; gap: 18px; align-items: center; margin: -6px 0 18px; padding: 11px 14px; border: 1px solid var(--border); border-radius: 10px; color: var(--muted); font-size: 12px; }
    .control-bar strong { margin-right: 8px; color: var(--text); }
    .refresh-button { padding: 7px 11px; border: 1px solid #405560; border-radius: 7px; background: var(--panel); color: var(--text); cursor: pointer; font: 700 10px/1 ui-monospace, monospace; letter-spacing: .05em; text-transform: uppercase; }
    .refresh-button:disabled { cursor: wait; opacity: .55; }
    .lanes { display: grid; gap: 16px; }
    .lane { overflow: hidden; border: 1px solid var(--border); border-radius: 18px; background: rgba(13,25,34,.88); box-shadow: 0 18px 50px rgba(0,0,0,.18); }
    .lane-head { display: flex; justify-content: space-between; gap: 20px; align-items: center; padding: 20px 22px; border-bottom: 1px solid var(--border); }
    .lane-title { display: flex; gap: 12px; align-items: baseline; }
    .lane-title span { color: var(--muted); font-size: 13px; }
    .release { max-width: 58%; text-align: right; }
    .release .commit { overflow: hidden; color: var(--muted); font-size: 13px; text-overflow: ellipsis; white-space: nowrap; }
    .release .ref { margin-top: 4px; color: var(--faint); font: 12px/1.4 ui-monospace, monospace; }
    .lane-scroll { padding: 18px; overflow-x: auto; }
    .steps { display: grid; grid-template-columns: repeat(5, minmax(180px, 1fr)); gap: 12px; min-width: 1000px; }
    .step { position: relative; min-height: 142px; padding: 15px; border: 1px solid var(--border); border-radius: 12px; background: var(--panel-raised); }
    .step:not(:last-child)::after { content: ""; position: absolute; z-index: 2; top: 50%; left: calc(100% + 1px); width: 12px; height: 1px; background: #39505c; }
    .step-top { display: flex; justify-content: space-between; gap: 8px; align-items: start; margin-bottom: 20px; }
    .step-number { color: var(--faint); font: 11px/1 ui-monospace, monospace; }
    .step h3 { margin-bottom: 7px; font-size: 16px; }
    .step-primary { margin-bottom: 7px; color: var(--text); font-size: 13px; line-height: 1.45; }
    .step-secondary { color: var(--muted); font-size: 12px; line-height: 1.45; }
    .step-link { color: inherit; }
    .step-control { display: flex; justify-content: flex-end; margin-top: 12px; }
    .block-button { padding: 5px 9px; border: 1px solid #405560; border-radius: 7px; background: transparent; color: var(--muted); cursor: pointer; font: 700 10px/1 ui-monospace, monospace; letter-spacing: .05em; text-transform: uppercase; }
    .block-button:hover { border-color: var(--warn); color: var(--text); }
    .block-button.unblock { border-color: #8b5847; color: #ffad89; }
    .step-live { border-color: color-mix(in srgb, var(--live) 55%, var(--border)); box-shadow: inset 0 0 0 1px rgba(120,199,255,.12); }
    .pulse { display: inline-block; width: 7px; height: 7px; margin-right: 6px; border-radius: 50%; background: var(--live); animation: pulse 1.5s infinite; }
    .promotion { display: flex; gap: 12px; align-items: center; margin: 2px 24px; color: var(--faint); font: 11px/1 ui-monospace, monospace; letter-spacing: .08em; text-transform: uppercase; }
    .promotion::before { content: "↓"; color: var(--live); font-size: 17px; }
    .diagnostics { margin-top: 20px; border: 1px solid var(--border); border-radius: 14px; background: rgba(13,25,34,.7); }
    .diagnostics summary { display: flex; justify-content: space-between; gap: 16px; padding: 17px 20px; cursor: pointer; font-weight: 700; list-style: none; }
    .diagnostics summary::-webkit-details-marker { display: none; }
    .diagnostics summary::after { content: "+"; color: var(--muted); font: 20px/1 monospace; }
    .diagnostics[open] summary::after { content: "−"; }
    .diagnostics-body { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; padding: 0 18px 18px; }
    .detail { padding: 16px; border: 1px solid var(--border); border-radius: 10px; background: rgba(255,255,255,.018); }
    .detail h3 { display: flex; justify-content: space-between; gap: 12px; margin-bottom: 10px; font-size: 14px; }
    .row { display: grid; grid-template-columns: 92px 1fr; gap: 12px; padding: 6px 0; border-top: 1px solid rgba(255,255,255,.04); font-size: 13px; }
    .row:first-of-type { border-top: 0; }
    .label { color: var(--muted); }
    .workflow-list { grid-column: 1 / -1; }
    .workflow-row { display: grid; grid-template-columns: 170px 120px 1fr auto; gap: 12px; align-items: center; padding: 9px 0; border-top: 1px solid rgba(255,255,255,.05); font-size: 13px; }
    .footer { margin: 14px 4px 0; color: var(--warn); font-size: 12px; }
    @keyframes pulse {
      0% { box-shadow: 0 0 0 0 rgba(120,199,255,.7); }
      70% { box-shadow: 0 0 0 8px rgba(120,199,255,0); }
      100% { box-shadow: 0 0 0 0 rgba(120,199,255,0); }
    }
    @media (max-width: 760px) {
      main { padding: 24px 14px 40px; }
      .page-head, .lane-head { align-items: start; flex-direction: column; }
      .updated, .release { max-width: none; text-align: left; }
      .attention-list, .diagnostics-body { grid-template-columns: 1fr; }
      .control-bar { align-items: start; flex-direction: column; }
      .attention-item { grid-template-columns: auto 110px 1fr; }
      .lane-scroll { overflow: visible; padding: 14px; }
      .steps { grid-template-columns: 1fr; min-width: 0; }
      .step { min-height: 0; }
      .step:not(:last-child)::after { top: calc(100% + 1px); left: 24px; width: 1px; height: 12px; }
      .workflow-row { grid-template-columns: 1fr auto; }
      .workflow-row .workflow-reason { grid-column: 1 / -1; }
    }
  </style>
</head>
<body>
  <main>
    <header class="page-head">
      <div>
        <div class="eyebrow">Local release control</div>
        <h1>New Haven delivery</h1>
        <div id="summary" class="summary">Loading current state...</div>
      </div>
      <div id="updated" class="updated">Connecting</div>
    </header>
    <div id="staleness" class="staleness" role="alert" hidden></div>
    <section id="attention" class="attention"></section>
    <section id="runners" class="runner-bar"></section>
    <section class="control-bar"><div><strong>Pipeline controls</strong>Stop prevents future runs; it never interrupts a deploy already in progress.</div><button id="refresh" class="refresh-button" onclick="refreshDashboard()">Refresh</button></section>
    <section class="lanes">
      <article id="beta-lane" class="lane"></article>
      <div class="promotion">Captain promotes the approved main commit</div>
      <article id="prod-lane" class="lane"></article>
    </section>
    <details class="diagnostics">
      <summary>Diagnostics and exact values <span class="eyebrow">expand</span></summary>
      <div id="diagnostics" class="diagnostics-body"></div>
    </details>
    <div id="errors" class="footer"></div>
  </main>
  <script>
    const fmt = (value) => value ?? "-";
    const REFRESH_SECONDS = __REFRESH_SECONDS__;
    const STALE_AFTER = Math.max(30, REFRESH_SECONDS * 8);
    const shortSha = (value) => value ? value.slice(0, 7) : "-";
    const labels = { OK: 'On target', WAITING: 'Waiting', WARN: 'Attention', BLOCKED: 'Blocked', FAIL: 'Failed', UNKNOWN: 'Not verified', LIVE: 'Running' };
    const badge = (status) => `<span class="badge status-${status}">${labels[status] || status}</span>`;
    const stageByName = (data, name) => data.pipeline.stages.find((stage) => stage.name === name) || { name, status: 'UNKNOWN', reason: 'stage unavailable', head_sha: null, url: null };
    function displayStatus(entity) {
      if (entity.status === 'BLOCKED') return 'BLOCKED';
      return entity.active ? 'LIVE' : entity.status;
    }
    function step(number, title, entity, primary, secondary, href = null, controlId = null) {
      const status = displayStatus(entity);
      const titleHtml = href ? `<a class="step-link" href="${href}">${title}</a>` : title;
      const control = controlId ? `<div class="step-control"><button class="block-button ${entity.blocked ? 'unblock' : ''}" onclick="toggleBlock('${controlId}', ${Boolean(entity.blocked)})">${entity.blocked ? 'Start' : 'Stop'}</button></div>` : '';
      return `
        <div class="step ${entity.active ? 'step-live' : ''}">
          <div class="step-top"><span class="step-number">0${number}</span>${badge(status)}</div>
          <h3>${entity.active ? '<span class="pulse"></span>' : ''}${titleHtml}</h3>
          <div class="step-primary">${primary}</div>
          <div class="step-secondary">${secondary}</div>
          ${control}
        </div>
      `;
    }
    function sourceEntity(ref) {
      return { status: ref.sha ? 'OK' : 'UNKNOWN', active: false };
    }
    function packEntity(client) {
      return { status: client.pack_url.ok ? 'OK' : 'FAIL', active: false };
    }
    function controlledStage(data, name, controlId) {
      const stage = { ...stageByName(data, name) };
      const block = (data.controls.blocks || {})[controlId];
      const runners = (data.runners.stages || {})[controlId];
      if (block && block.blocked) {
        return { ...stage, status: 'BLOCKED', reason: block.reason || 'manually blocked', runner_reason: runners ? runners.reason : 'runner state unavailable', active: false, blocked: true };
      }
      if (!stage.active && runners && runners.status === 'FAIL' && !['OK', 'FAIL'].includes(stage.status)) {
        return { ...stage, status: runners.status, reason: runners.reason, runner_reason: runners.reason, blocked: false };
      }
      return { ...stage, runner_reason: runners ? runners.reason : 'runner state unavailable', blocked: false };
    }
    function effectiveClient(client, publishStage) {
      return ['BLOCKED', 'WAITING'].includes(publishStage.status) || publishStage.active ? publishStage : client;
    }
    function effectiveServer(server, deployStage) {
      if (deployStage.active) {
        return { ...server, status: 'WAITING', reason: 'restart in progress', active: false };
      }
      if (deployStage.status === 'WAITING' && server.status !== 'FAIL') {
        return { ...server, status: 'WAITING', reason: deployStage.reason, active: false };
      }
      return server;
    }
    function renderLane(name, refName, ref, steps) {
      return `
        <header class="lane-head">
          <div class="lane-title"><h2>${name}</h2><span>${refName}</span></div>
          <div class="release">
            <div class="commit">${fmt(ref.title)}</div>
            <div class="ref">${shortSha(ref.sha)} · ${fmt(ref.version)}</div>
          </div>
        </header>
        <div class="lane-scroll"><div class="steps">${steps.join('')}</div></div>
      `;
    }
    function attentionSignals(data, controlledStages, betaServer, betaClient, prodClient) {
      return [
        ['Beta server', betaServer], ['Beta client', betaClient],
        ['Prod server', data.servers.prod], ['Prod client', prodClient],
        ...controlledStages.map((stage) => [stage.name, stage]),
      ].filter(([, entity]) => ['WARN', 'UNKNOWN', 'FAIL'].includes(displayStatus(entity)));
    }
    function renderAttention(data, controlledStages, betaServer, betaClient, prodClient) {
      const signals = attentionSignals(data, controlledStages, betaServer, betaClient, prodClient);
      if (!signals.length) {
        return `<div class="attention-head"><h2 class="attention-title">No issues detected</h2>${badge('OK')}</div>`;
      }
      const hasIssue = signals.some(([, entity]) => ['WARN', 'FAIL'].includes(displayStatus(entity)));
      const heading = hasIssue ? `${signals.length} issue${signals.length === 1 ? '' : 's'} need attention` : `${signals.length} signal${signals.length === 1 ? '' : 's'} not verified`;
      return `
        <div class="attention-head">
          <h2 class="attention-title">${heading}</h2>
          ${badge(hasIssue ? 'WARN' : 'UNKNOWN')}
        </div>
        <ul class="attention-list">${signals.map(([name, entity]) => `
          <li class="attention-item">${badge(displayStatus(entity))}<strong>${name}</strong><span>${fmt(entity.reason)}</span></li>
        `).join('')}</ul>
      `;
    }
    function renderRunners(data) {
      const items = data.runners.items || [];
      if (!items.length) return '<span class="runner-label">Runner state unavailable</span>';
      return '<span class="runner-label">Runners</span>' + items.map((runner) => {
        const stateClass = runner.status !== 'online' ? 'offline' : (runner.busy ? 'busy' : '');
        const state = runner.status !== 'online' ? 'offline' : (runner.busy ? 'busy' : 'available');
        const roles = runner.labels.filter((label) => ['nh-build', 'nh-beta', 'nh-prod'].includes(label)).join(' · ');
        return `<span class="runner ${stateClass}"><span class="runner-dot"></span><strong>${runner.name}</strong><span class="runner-meta">${state} · ${roles}</span></span>`;
      }).join('');
    }
    function row(label, value) {
      return `<div class="row"><div class="label">${label}</div><div>${value}</div></div>`;
    }
    function serverDetail(name, server) {
      return `<section class="detail"><h3>${name} server ${badge(server.status)}</h3>
        ${row('Reason', server.reason)}
        ${row('Desired', `<span class="mono">${shortSha(server.desired.sha)}</span> · ${fmt(server.desired.version)}`)}
        ${row('Deployed', `<span class="mono">${shortSha(server.deployed.sha)}</span> · ${fmt(server.deployed.version)}`)}
        ${row('Runtime', fmt(server.runtime.summary))}
        ${row('Observed', fmt(server.observed_at))}</section>`;
    }
    function clientDetail(name, client) {
      return `<section class="detail"><h3>${name} client ${badge(client.status)}</h3>
        ${row('Reason', client.reason)}
        ${row('Desired', `<span class="mono">${shortSha(client.desired.sha)}</span> · ${fmt(client.desired.version)}`)}
        ${row('Published', `<span class="mono">${shortSha(client.published.sha)}</span> · ${fmt(client.published.version)}`)}
        ${row('Pack', client.pack_url.ok ? `<a href="${client.pack_url.url}">reachable</a>` : fmt(client.pack_url.error))}
        ${row('Marker', client.marker_url.ok ? `<a href="${client.marker_url.url}">reachable</a>` : fmt(client.marker_url.summary || client.marker_url.error))}</section>`;
    }
    function renderDiagnostics(data, controlledStages) {
      const workflows = controlledStages.map((stage) => `
        <div class="workflow-row"><strong>${stage.name}</strong>${badge(displayStatus(stage))}
        <span class="workflow-reason">${stage.reason} · ${stage.runner_reason || 'runner state unavailable'} · <span class="mono">${shortSha(stage.head_sha)}</span></span>
        ${stage.url ? `<a href="${stage.url}">open run</a>` : '-'}</div>`).join('');
      return serverDetail('Beta', data.servers.beta) + serverDetail('Prod', data.servers.prod)
        + clientDetail('Beta', data.clients.beta) + clientDetail('Prod', data.clients.prod)
        + `<section class="detail workflow-list"><h3>Workflow runs</h3>${workflows}</section>`;
    }
    let currentData = null;
    function ageSeconds() {
      if (!currentData || !currentData.generated_at) return null;
      const stamped = Date.parse(currentData.generated_at);
      if (Number.isNaN(stamped)) return null;
      return (Date.now() - stamped) / 1000;
    }
    // Runs on a 1s ticker independent of the data stream: if updates stop
    // arriving, the snapshot ages in place and the page must say so rather than
    // keep claiming it is live. This is the client half of the freshness guard.
    function renderFreshness() {
      const updated = document.getElementById('updated');
      const banner = document.getElementById('staleness');
      const age = ageSeconds();
      if (age === null) {
        updated.textContent = 'Connecting';
        banner.hidden = true;
        document.body.classList.remove('stale');
        return;
      }
      const stale = age >= STALE_AFTER;
      document.body.classList.toggle('stale', stale);
      const heading = stale ? 'Last update' : `Live · refresh every ${REFRESH_SECONDS}s`;
      updated.innerHTML = `${heading}<br>${fmt(currentData.generated_at)} · ${Math.round(age)}s ago`;
      if (stale) {
        banner.hidden = false;
        banner.textContent = `Status is ${Math.round(age)}s old (stale after ${STALE_AFTER}s) — the collector may be stalled. Values below are NOT live.`;
      } else {
        banner.hidden = true;
      }
    }
    async function toggleBlock(stage, currentlyBlocked) {
      const blocked = !currentlyBlocked;
      let reason = '';
      if (blocked) {
        reason = window.prompt('Why should future runs of this stage stop?', 'Stopped from the local dashboard');
        if (reason === null) return;
      } else if (stage.includes('prod')) {
        const confirmation = window.prompt(`Starting ${stage} removes the production safety block. Type START PROD to continue.`);
        if (confirmation !== 'START PROD') return;
      } else if (!window.confirm(`Start future runs of ${stage}?`)) {
        return;
      }
      const response = await fetch(`/api/blocks/${stage}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ blocked, reason }),
      });
      if (!response.ok) {
        window.alert(`Could not update block: ${response.status}`);
        return;
      }
      const entry = await response.json();
      if (currentData) {
        currentData.controls.blocks[stage] = entry;
        renderAll(currentData);
      }
    }
    async function refreshDashboard() {
      const button = document.getElementById('refresh');
      button.disabled = true;
      button.textContent = 'Refreshing';
      await loadInitial();
      button.disabled = false;
      button.textContent = 'Refresh';
    }
    function renderAll(data) {
      currentData = data;
      const ci = controlledStage(data, 'CI', 'ci');
      const deployBeta = controlledStage(data, 'Beta Handoff: Server', 'deploy-beta');
      const publishBeta = controlledStage(data, 'Beta Handoff: Client', 'publish-beta-client');
      const deployProd = controlledStage(data, 'Prod Handoff: Server', 'deploy-prod');
      const publishProd = controlledStage(data, 'Prod Handoff: Client', 'publish-prod-client');
      const controlledStages = [ci, deployBeta, publishBeta, deployProd, publishProd];
      const betaServer = effectiveServer(data.servers.beta, deployBeta);
      const betaClient = effectiveClient(data.clients.beta, publishBeta);
      const prodClient = effectiveClient(data.clients.prod, publishProd);
      document.getElementById('summary').innerHTML = `${badge(displayStatus(data.overall))}<span>${data.overall.reason}</span>`;
      renderFreshness();
      const attention = document.getElementById('attention');
      attention.innerHTML = renderAttention(data, controlledStages, betaServer, betaClient, prodClient);
      attention.classList.toggle('all-clear', attentionSignals(data, controlledStages, betaServer, betaClient, prodClient).length === 0);
      document.getElementById('runners').innerHTML = renderRunners(data);
      document.getElementById('beta-lane').innerHTML = renderLane('Beta', 'automatic from main', data.desired.main, [
        step(1, 'Source', sourceEntity(data.desired.main), `<span class="mono">main · ${shortSha(data.desired.main.sha)}</span>`, fmt(data.desired.main.version)),
        step(2, 'Checks', ci, ci.reason, ci.runner_reason, ci.url, 'ci'),
        step(3, 'Deploy', deployBeta, deployBeta.reason, deployBeta.runner_reason, deployBeta.url, 'deploy-beta'),
        step(4, 'Server', betaServer, fmt(data.servers.beta.runtime.summary), betaServer.reason),
        step(5, 'Client pack', betaClient, betaClient.reason, publishBeta.runner_reason, publishBeta.url, 'publish-beta-client'),
      ]);
      document.getElementById('prod-lane').innerHTML = renderLane('Production', 'promoted to release/prod', data.desired.prod, [
        step(1, 'Source', sourceEntity(data.desired.prod), `<span class="mono">release/prod · ${shortSha(data.desired.prod.sha)}</span>`, fmt(data.desired.prod.version)),
        step(2, 'Deploy', deployProd, deployProd.reason, deployProd.runner_reason, deployProd.url, 'deploy-prod'),
        step(3, 'Server', data.servers.prod, fmt(data.servers.prod.runtime.summary), data.servers.prod.reason),
        step(4, 'Client pack', prodClient, prodClient.reason, publishProd.runner_reason, publishProd.url, 'publish-prod-client'),
        step(5, 'Players', packEntity(data.clients.prod), data.clients.prod.pack_url.ok ? 'Pack host is reachable' : 'Pack host is unreachable', 'pack.mzalea.com', data.clients.prod.pack_url.url),
      ]);
      document.getElementById('diagnostics').innerHTML = renderDiagnostics(data, controlledStages);
      document.getElementById('errors').textContent = data.errors.length ? data.errors.join(' | ') : '';
    }

    async function loadInitial() {
      try {
        const response = await fetch('/api/status', { cache: 'no-store' });
        renderAll(await response.json());
      } catch (error) {
        document.getElementById('summary').textContent = `Dashboard unavailable: ${error}`;
      }
    }

    function startStream() {
      const stream = new EventSource('/api/stream');
      stream.onmessage = (event) => renderAll(JSON.parse(event.data));
      stream.onerror = () => {
        document.getElementById('errors').textContent = 'live stream disconnected; waiting to reconnect';
      };
    }

    loadInitial();
    startStream();
    setInterval(renderFreshness, 1000);
  </script>
</body>
</html>
"""


class CommandResult(NamedTuple):
    ok: bool
    stdout: str = ""
    stderr: str = ""
    error: str | None = None


def now_utc() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def iso_timestamp(value: str | None) -> str | None:
    if not value:
        return None
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return value
    return parsed.astimezone(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


# A status tool that keeps serving the last snapshot after its collector wedges
# is worse than one that admits it is blind. These thresholds turn snapshot age
# into an explicit signal: "stale" warns the viewer and fails healthz; "dead"
# means the collector has almost certainly stopped, so the process should exit
# and let systemd restart it.
#
# DEAD must sit ABOVE one full worst-case collection cycle, or a slow-but-healthy
# cycle would restart-loop a working process. collect_snapshot runs many
# sequential external calls, each bounded by its own timeout: up to ~7 gh calls
# (GITHUB_TIMEOUT 8s) + docker (CMD_TIMEOUT 8s) + prod ssh (SSH_TIMEOUT 8s) +
# 4 client fetches (HTTP_TIMEOUT 5s) + runner gh (8s) ≈ 100s worst case. The 180s
# floor clears that with headroom. If you raise any *_TIMEOUT above, re-check this.
STALE_FLOOR_SECONDS = 30
DEAD_FLOOR_SECONDS = 180


def freshness_thresholds(refresh_seconds: int) -> tuple[int, int]:
    stale = max(STALE_FLOOR_SECONDS, refresh_seconds * 8)
    dead = max(DEAD_FLOOR_SECONDS, refresh_seconds * 25)
    return stale, dead


def classify_freshness(age_seconds: float, refresh_seconds: int) -> str:
    stale, dead = freshness_thresholds(refresh_seconds)
    if age_seconds >= dead:
        return "dead"
    if age_seconds >= stale:
        return "stale"
    return "live"


def healthz_payload(age_seconds: float, refresh_seconds: int, generated_at: str) -> tuple[dict[str, Any], int]:
    """Body + HTTP status for /api/healthz. 503 once the snapshot is no longer live
    so an external monitor sees a stalled collector instead of a false OK."""
    stale_after, _dead = freshness_thresholds(refresh_seconds)
    state = classify_freshness(age_seconds, refresh_seconds)
    ok = state == "live"
    payload = {
        "ok": ok,
        "freshness": state,
        "generated_at": generated_at,
        "age_seconds": round(age_seconds, 1),
        "stale_after_seconds": stale_after,
    }
    return payload, (200 if ok else 503)


def run_command(args: list[str], timeout: int = CMD_TIMEOUT) -> CommandResult:
    try:
        result = subprocess.run(args, capture_output=True, text=True, timeout=timeout, check=True)
    except FileNotFoundError as exc:
        return CommandResult(False, error=str(exc))
    except subprocess.TimeoutExpired as exc:
        return CommandResult(False, stdout=exc.stdout or "", stderr=exc.stderr or "", error="timed out")
    except subprocess.CalledProcessError as exc:
        return CommandResult(False, stdout=exc.stdout or "", stderr=exc.stderr or "", error=f"exit {exc.returncode}")
    return CommandResult(True, stdout=result.stdout)


def fetch_url(url: str, timeout: int = HTTP_TIMEOUT) -> tuple[bool, str | None, str | None]:
    request = urllib.request.Request(url, headers={"User-Agent": "new-haven-dashboard"})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return True, response.read().decode("utf-8"), None
    except (urllib.error.URLError, TimeoutError, ValueError) as exc:
        return False, None, str(exc)


def severity_rank(status: str) -> int:
    return {"OK": 0, "WAITING": 0, "WARN": 1, "UNKNOWN": 2, "BLOCKED": 3, "FAIL": 4}.get(status, 2)


def load_pipeline_blocks(path: Path = BLOCKS_PATH) -> dict[str, dict[str, Any]]:
    if not path.exists():
        return {}
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise RuntimeError(f"cannot read pipeline block state: {exc}") from exc
    blocks = payload.get("blocks") if isinstance(payload, dict) else None
    if not isinstance(blocks, dict):
        raise RuntimeError("pipeline block state has no blocks object")
    return blocks


def set_pipeline_block(stage: str, blocked: bool, reason: str, path: Path = BLOCKS_PATH) -> dict[str, Any]:
    if stage not in PIPELINE_CONTROLS:
        raise ValueError(f"unknown pipeline stage: {stage}")
    with BLOCK_WRITE_LOCK:
        blocks = load_pipeline_blocks(path)
        entry = {
            "blocked": blocked,
            "reason": reason.strip() if blocked else "",
            "updated_at": now_utc(),
        }
        blocks[stage] = entry
        path.parent.mkdir(parents=True, exist_ok=True)
        temporary = path.with_suffix(".tmp")
        temporary.write_text(json.dumps({"schema_version": 1, "blocks": blocks}, indent=2) + "\n", encoding="utf-8")
        os.chmod(temporary, 0o600)
        temporary.replace(path)
        return entry


def evaluate_runner_health(runners: list[dict[str, Any]], required_labels: list[str]) -> dict[str, Any]:
    required = set(required_labels)
    eligible = [runner for runner in runners if required.issubset(set(runner.get("labels") or []))]
    online = [runner for runner in eligible if runner.get("status") == "online"]
    available = [runner for runner in online if not runner.get("busy")]
    if not eligible:
        status, reason = "FAIL", "no runner has the required labels"
    elif not online:
        status, reason = "FAIL", "all eligible runners are offline"
    elif not available:
        status, reason = "WAITING", "all eligible runners are busy"
    else:
        status, reason = "OK", f"{len(available)} of {len(eligible)} eligible runners available"
    return {
        "status": status,
        "reason": reason,
        "required_labels": required_labels,
        "eligible": [runner.get("name") for runner in eligible],
        "online": [runner.get("name") for runner in online],
        "available": [runner.get("name") for runner in available],
        "active": False,
    }


def stage_active(run_status: str | None, conclusion: str | None) -> bool:
    return run_status == "in_progress" and conclusion != "success"


def summarize_runtime(name: str, state: dict[str, Any] | None, error: str | None) -> dict[str, Any]:
    if error:
        return {"status": "UNKNOWN", "summary": error, "started_at": None, "health": None}
    if not state:
        return {"status": "UNKNOWN", "summary": f"{name} state unavailable", "started_at": None, "health": None}
    running = bool(state.get("Running"))
    health = ((state.get("Health") or {}).get("Status") or "unknown").lower()
    status = str(state.get("Status") or "unknown")
    summary = status
    if health != "unknown":
        summary = f"{status} / {health}"
    return {
        "status": "OK" if running and health in {"healthy", "unknown"} else "FAIL",
        "summary": summary,
        "started_at": iso_timestamp(state.get("StartedAt")),
        "health": health,
    }


def evaluate_server_status(
    desired: dict[str, Any],
    deployed: dict[str, Any] | None,
    runtime: dict[str, Any],
    failure: dict[str, Any] | None = None,
) -> tuple[str, str]:
    if failure:
        detail = failure.get("failure") or {}
        return "FAIL", f"quarantined after handoff failure at {detail.get('stage') or 'unknown stage'}: {detail.get('action') or 'operator action required'}"
    runtime_status = runtime.get("status", "UNKNOWN")
    if runtime_status == "FAIL":
        return "FAIL", "runtime unhealthy"
    if runtime_status == "UNKNOWN":
        return "UNKNOWN", runtime.get("summary", "runtime unknown")
    if not deployed:
        return "UNKNOWN", "healthy runtime, exact deployed SHA unknown"
    source = deployed.get("source") or {}
    if source.get("dirty"):
        return "WARN", "running a dirty deployment"
    if deployed.get("version") != desired.get("version"):
        return "WARN", "deployed version differs from desired"
    if deployed.get("source", {}).get("sha") != desired.get("sha"):
        return "WARN", "deployed SHA differs from desired"
    return "OK", "runtime and deployed marker match desired state"


def evaluate_client_status(
    desired: dict[str, Any],
    published: dict[str, Any] | None,
    pack_ok: bool,
    marker_missing: bool = False,
    pack_hash: str | None = None,
) -> tuple[str, str]:
    if not pack_ok:
        return "FAIL", "pack URL unreachable"
    if not published:
        if marker_missing:
            return "UNKNOWN", "pack reachable, publication marker not written yet"
        return "UNKNOWN", "pack reachable, exact published SHA unknown"
    if published.get("pack_toml_sha256") and published.get("pack_toml_sha256") != pack_hash:
        return "WARN", "publication marker does not match the reachable pack"
    if published.get("version") != desired.get("version"):
        return "WARN", "published version differs from desired"
    if (published.get("source") or {}).get("sha") != desired.get("sha"):
        return "WARN", "published SHA differs from desired"
    return "OK", "published pack matches desired state"


def evaluate_pipeline_stage(
    label: str,
    workflow_name: str,
    runs: list[dict[str, Any]],
    branch: str,
    desired_sha: str | None,
    run_title: str | None = None,
) -> dict[str, Any]:
    relevant = [
        run for run in runs
        if run.get("workflowName") == workflow_name
        and (run.get("displayTitle") == run_title if run_title else run.get("headBranch") == branch)
    ]
    stage = {
        "name": label,
        "status": "UNKNOWN",
        "reason": "no matching runs",
        "url": None,
        "head_sha": None,
        "branch": branch,
        "commit_title": None,
        "active": False,
    }
    if not desired_sha:
        stage["reason"] = "desired SHA unknown"
        return stage
    for run in relevant:
        manual_channel_run = bool(run_title and run.get("event") == "workflow_dispatch")
        if run.get("headSha") == desired_sha or manual_channel_run:
            stage.update(
                url=run.get("url"),
                head_sha=run.get("headSha"),
                branch=run.get("headBranch") or branch,
                commit_title=run.get("displayTitle"),
            )
            conclusion = run.get("conclusion")
            status = run.get("status")
            stage["active"] = stage_active(status, conclusion)
            if conclusion == "success":
                reason = "latest manual channel run succeeded" if manual_channel_run else "latest desired SHA succeeded"
                stage.update(status="OK", reason=reason)
            elif status in {"queued", "waiting", "pending", "requested"}:
                stage.update(status="WAITING", reason="waiting for eligible runner")
            elif status != "completed":
                stage.update(status="WARN", reason=f"run is {status}")
            else:
                stage.update(status="FAIL", reason=f"run concluded {conclusion}")
            return stage
    if relevant:
        latest = relevant[0]
        stage.update(
            url=latest.get("url"),
            head_sha=latest.get("headSha"),
            branch=latest.get("headBranch") or branch,
            commit_title=latest.get("displayTitle"),
            status="WAITING",
            reason="waiting for run for desired SHA",
            active=stage_active(latest.get("status"), latest.get("conclusion")),
        )
    else:
        stage.update(status="WARN", reason="no run found for desired channel" if run_title else "no run found for desired branch")
    return stage


def parse_marker(text: str | None) -> dict[str, Any] | None:
    if not text:
        return None
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        return None


def docker_state(container: str) -> tuple[dict[str, Any] | None, str | None]:
    result = run_command(["docker", "inspect", "-f", "{{json .State}}", container], timeout=CMD_TIMEOUT)
    if not result.ok:
        return None, result.error or result.stderr or "docker inspect failed"
    try:
        return json.loads(result.stdout), None
    except json.JSONDecodeError:
        return None, "invalid docker state"


def remote_read(marker_path: str, failure_path: str, container: str) -> tuple[dict[str, Any] | None, dict[str, Any] | None, dict[str, Any] | None, str | None]:
    script = (
        f"if [ -f '{marker_path}' ]; then cat '{marker_path}'; else echo null; fi; "
        "printf '\n__FAILURE__\n'; "
        f"if [ -f '{failure_path}' ]; then cat '{failure_path}'; else echo null; fi; "
        "printf '\n__STATE__\n'; "
        f"docker inspect -f '{{{{json .State}}}}' {container} 2>/dev/null || echo null"
    )
    result = run_command(
        ["ssh", "-o", "BatchMode=yes", "-o", "ConnectTimeout=3", PROD_SSH_HOST, script],
        timeout=SSH_TIMEOUT,
    )
    if not result.ok:
        return None, None, None, result.error or result.stderr or "ssh failed"
    markers_text, _, state_text = result.stdout.partition("\n__STATE__\n")
    marker_text, _, failure_text = markers_text.partition("\n__FAILURE__\n")
    marker = parse_marker(marker_text.strip())
    failure = parse_marker(failure_text.strip())
    try:
        state = json.loads(state_text.strip()) if state_text.strip() and state_text.strip() != "null" else None
    except json.JSONDecodeError:
        state = None
    return marker, failure, state, None


def gh_json(args: list[str]) -> Any:
    result = run_command(["gh", *args], timeout=GITHUB_TIMEOUT)
    if not result.ok:
        raise RuntimeError(result.error or result.stderr or "gh command failed")
    return json.loads(result.stdout)


def gh_text(args: list[str]) -> str:
    result = run_command(["gh", *args], timeout=GITHUB_TIMEOUT)
    if not result.ok:
        raise RuntimeError(result.error or result.stderr or "gh command failed")
    return result.stdout.strip()


def github_ref_sha(ref: str) -> str:
    data = gh_json(["api", f"repos/{GH_REPO}/commits?sha={ref}&per_page=1"])
    if not data:
        raise RuntimeError(f"no commit found for {ref}")
    return data[0]["sha"]


def github_pack_version(ref: str) -> str:
    data = gh_json(["api", f"repos/{GH_REPO}/contents/pack/version.toml?ref={ref}"])
    content = base64.b64decode(data["content"]).decode("utf-8")
    for line in content.splitlines():
        stripped = line.strip()
        if stripped.startswith("version") and '"' in stripped:
            return stripped.split('"')[1]
    raise RuntimeError(f"no version found for {ref}")


def github_commit_title(sha: str) -> str:
    data = gh_json(["api", f"repos/{GH_REPO}/commits/{sha}"])
    return str((data.get("commit") or {}).get("message") or "").splitlines()[0]


def collect_desired_and_pipeline() -> tuple[dict[str, Any], list[dict[str, Any]], list[str]]:
    errors: list[str] = []
    desired = {
        "main": {"sha": None, "version": None, "title": None},
        "prod": {"sha": None, "version": None, "title": None},
    }
    runs: list[dict[str, Any]] = []
    try:
        desired["main"]["sha"] = github_ref_sha("main")
        desired["prod"]["sha"] = github_ref_sha("release/prod")
        desired["main"]["version"] = github_pack_version("main")
        desired["prod"]["version"] = github_pack_version("release/prod")
        desired["main"]["title"] = github_commit_title(desired["main"]["sha"])
        desired["prod"]["title"] = github_commit_title(desired["prod"]["sha"])
        runs = gh_json([
            "run",
            "list",
            "--repo",
            GH_REPO,
            "--limit",
            "40",
            "--json",
            "workflowName,displayTitle,headBranch,headSha,event,status,conclusion,createdAt,updatedAt,url",
        ])
    except Exception as exc:  # pragma: no cover - exercised via tests around evaluators
        errors.append(f"GitHub: {exc}")
    return desired, runs, errors


def collect_runner_health() -> tuple[dict[str, Any], list[str]]:
    errors: list[str] = []
    runners: list[dict[str, Any]] = []
    try:
        payload = gh_json(["api", f"repos/{GH_REPO}/actions/runners"])
        for runner in payload.get("runners") or []:
            runners.append({
                "name": runner.get("name"),
                "os": runner.get("os"),
                "status": runner.get("status"),
                "busy": bool(runner.get("busy")),
                "labels": [label.get("name") for label in runner.get("labels") or [] if label.get("name")],
            })
    except Exception as exc:
        errors.append(f"runners: {exc}")
    stages = {
        stage: evaluate_runner_health(runners, control["required_labels"])
        for stage, control in PIPELINE_CONTROLS.items()
    }
    return {"items": runners, "stages": stages}, errors


def collect_server(name: str, desired: dict[str, Any], marker: dict[str, Any] | None, failure: dict[str, Any] | None, state: dict[str, Any] | None, error: str | None) -> dict[str, Any]:
    runtime = summarize_runtime(name, state, error)
    status, reason = evaluate_server_status(desired, marker, runtime, failure)
    return {
        "status": status,
        "reason": reason,
        "active": False,
        "desired": desired,
        "deployed": {
            "sha": ((marker or {}).get("source") or {}).get("sha"),
            "version": (marker or {}).get("version"),
            "dirty": ((marker or {}).get("source") or {}).get("dirty"),
        },
        "runtime": runtime,
        "handoff_failure": failure,
        "observed_at": now_utc(),
    }


def collect_client(channel: str, desired: dict[str, Any], base_url: str) -> tuple[dict[str, Any], list[str]]:
    errors: list[str] = []
    marker_url = f"{base_url}/status.json"
    pack_url = f"{base_url}/pack.toml"
    marker_ok, marker_body, marker_error = fetch_url(marker_url)
    pack_ok, pack_body, pack_error = fetch_url(pack_url)
    marker = parse_marker(marker_body) if marker_ok else None
    marker_missing = bool(marker_error and "404" in marker_error)
    pack_version = None
    pack_hash = hashlib.sha256(pack_body.encode("utf-8")).hexdigest() if pack_body is not None else None
    if pack_body:
        for line in pack_body.splitlines():
            stripped = line.strip()
            if stripped.startswith("version") and '"' in stripped:
                pack_version = stripped.split('"')[1]
                break
    status, reason = evaluate_client_status(desired, marker, pack_ok, marker_missing=marker_missing, pack_hash=pack_hash)
    if marker_error and not marker_missing:
        errors.append(f"{channel} marker: {marker_error}")
    if pack_error:
        errors.append(f"{channel} pack: {pack_error}")
    return {
        "status": status,
        "reason": reason,
        "active": False,
        "desired": desired,
        "published": {
            "sha": ((marker or {}).get("source") or {}).get("sha"),
            "version": pack_version or (marker or {}).get("version"),
            "pack_toml_sha256": (marker or {}).get("pack_toml_sha256"),
        },
        "pack_url": {"url": pack_url, "ok": pack_ok, "error": pack_error},
        "marker_url": {
            "url": marker_url,
            "ok": marker_ok,
            "error": marker_error,
            "summary": "not published yet" if marker_missing else None,
        },
    }, errors


def collect_snapshot(repo_root: Path) -> dict[str, Any]:
    desired, runs, errors = collect_desired_and_pipeline()
    stages = [
        evaluate_pipeline_stage("CI", "CI", runs, "main", desired["main"]["sha"]),
        evaluate_pipeline_stage("Beta Handoff: Client", "Deploy Beta", runs, "main", desired["main"]["sha"]),
        evaluate_pipeline_stage("Beta Handoff: Server", "Deploy Beta", runs, "main", desired["main"]["sha"]),
        evaluate_pipeline_stage("Prod Handoff: Client", "Deploy Prod", runs, "release/prod", desired["prod"]["sha"]),
        evaluate_pipeline_stage("Prod Handoff: Server", "Deploy Prod", runs, "release/prod", desired["prod"]["sha"]),
    ]

    beta_marker = None
    beta_failure = None
    beta_marker_path = repo_root / "server" / "beta" / "data" / ".newhaven-deploy.json"
    if beta_marker_path.exists():
        beta_marker = parse_marker(beta_marker_path.read_text(encoding="utf-8"))
    beta_failure_path = repo_root / "server" / "beta" / "data" / ".newhaven-handoff-failure.json"
    if beta_failure_path.exists():
        beta_failure = parse_marker(beta_failure_path.read_text(encoding="utf-8"))
    beta_state, beta_error = docker_state(BETA_CONTAINER)
    beta = collect_server("beta", desired["main"], beta_marker, beta_failure, beta_state, beta_error)

    prod_marker, prod_failure, prod_state, prod_error = remote_read(
        "/opt/new-haven/server/data/.newhaven-deploy.json",
        "/opt/new-haven/server/data/.newhaven-handoff-failure.json",
        PROD_CONTAINER,
    )
    prod = collect_server("prod", desired["prod"], prod_marker, prod_failure, prod_state, prod_error)
    if prod_error:
        errors.append(f"prod: {prod_error}")
    if beta_error:
        errors.append(f"beta: {beta_error}")

    beta_client, beta_client_errors = collect_client("beta", desired["main"], f"{PACK_HOST}/beta")
    prod_client, prod_client_errors = collect_client("prod", desired["prod"], PACK_HOST)
    errors.extend(beta_client_errors)
    errors.extend(prod_client_errors)

    runner_health, runner_errors = collect_runner_health()
    errors.extend(runner_errors)
    try:
        blocks = load_pipeline_blocks()
    except RuntimeError as exc:
        blocks = {}
        errors.append(f"controls: {exc}")

    overall_status = "OK"
    overall_reason = "all visible signals align"
    for candidate_status, candidate_reason in [
        (beta["status"], f"beta: {beta['reason']}"),
        (prod["status"], f"prod: {prod['reason']}"),
        (beta_client["status"], f"beta client: {beta_client['reason']}"),
        (prod_client["status"], f"prod client: {prod_client['reason']}"),
        *[(stage["status"], f"{stage['name']}: {stage['reason']}") for stage in stages],
        *[(health["status"], f"{PIPELINE_CONTROLS[stage]['label']} runner: {health['reason']}") for stage, health in runner_health["stages"].items()],
        *[("BLOCKED", f"{PIPELINE_CONTROLS[stage]['label']}: {entry.get('reason') or 'manually blocked'}") for stage, entry in blocks.items() if stage in PIPELINE_CONTROLS and entry.get("blocked")],
    ]:
        if severity_rank(candidate_status) > severity_rank(overall_status):
            overall_status = candidate_status
            overall_reason = candidate_reason

    return {
        "schema_version": 1,
        "generated_at": now_utc(),
        "overall": {"status": overall_status, "reason": overall_reason, "active": any(stage.get("active") for stage in stages)},
        "desired": desired,
        "pipeline": {"stages": stages},
        "runners": runner_health,
        "controls": {"blocks": blocks},
        "servers": {"beta": beta, "prod": prod},
        "clients": {"beta": beta_client, "prod": prod_client},
        "errors": errors,
    }


class SnapshotStore:
    def __init__(self, repo_root: Path, refresh_seconds: int) -> None:
        self.repo_root = repo_root
        self.refresh_seconds = refresh_seconds
        self._lock = threading.Lock()
        self._condition = threading.Condition(self._lock)
        self._version = 0
        self._updated_monotonic = time.monotonic()
        self._snapshot = {
            "schema_version": 1,
            "generated_at": now_utc(),
            "overall": {"status": "UNKNOWN", "reason": "initializing", "active": False},
            "desired": {"main": {"sha": None, "version": None}, "prod": {"sha": None, "version": None}},
            "pipeline": {"stages": []},
            "runners": {"items": [], "stages": {}},
            "controls": {"blocks": {}},
            "servers": {"beta": {}, "prod": {}},
            "clients": {"beta": {}, "prod": {}},
            "errors": [],
        }
        self._thread = threading.Thread(target=self._loop, daemon=True)

    def start(self) -> None:
        self._thread.start()

    def snapshot(self) -> dict[str, Any]:
        with self._lock:
            return json.loads(json.dumps(self._snapshot))

    def seconds_since_update(self) -> float:
        # Monotonic on purpose: server-side age (healthz + watchdog) must be immune
        # to NTP steps. The browser measures its own age from generated_at vs
        # Date.now() instead, so a slept-then-woken tab still shows stale correctly.
        with self._lock:
            return time.monotonic() - self._updated_monotonic

    def wait_for_update(self, last_version: int, timeout: float = 15.0) -> tuple[int, dict[str, Any]]:
        with self._condition:
            self._condition.wait_for(lambda: self._version != last_version, timeout=timeout)
            return self._version, json.loads(json.dumps(self._snapshot))

    def _loop(self) -> None:
        while True:
            try:
                snapshot = collect_snapshot(self.repo_root)
            except Exception as exc:  # pragma: no cover - defensive runtime guard
                snapshot = {
                    "schema_version": 1,
                    "generated_at": now_utc(),
                    "overall": {"status": "UNKNOWN", "reason": f"collector crashed: {exc}", "active": False},
                    "desired": {"main": {"sha": None, "version": None}, "prod": {"sha": None, "version": None}},
                    "pipeline": {"stages": []},
                    "runners": {"items": [], "stages": {}},
                    "controls": {"blocks": {}},
                    "servers": {"beta": {}, "prod": {}},
                    "clients": {"beta": {}, "prod": {}},
                    "errors": [f"collector crashed: {exc}"],
                }
            with self._condition:
                self._snapshot = snapshot
                self._version += 1
                self._updated_monotonic = time.monotonic()
                self._condition.notify_all()
            time.sleep(self.refresh_seconds)


def make_handler(store: SnapshotStore) -> type[BaseHTTPRequestHandler]:
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self) -> None:  # noqa: N802
            if self.path == "/":
                self._send_html(HTML.replace("__REFRESH_SECONDS__", str(store.refresh_seconds)))
                return
            if self.path == "/api/status":
                self._send_json(store.snapshot())
                return
            if self.path == "/api/stream":
                self._send_stream()
                return
            if self.path == "/api/healthz":
                payload, status = healthz_payload(
                    store.seconds_since_update(),
                    store.refresh_seconds,
                    store.snapshot()["generated_at"],
                )
                self._send_json(payload, status=status)
                return
            self.send_error(404)

        def do_POST(self) -> None:  # noqa: N802
            prefix = "/api/blocks/"
            if not self.path.startswith(prefix):
                self.send_error(404)
                return
            origin = self.headers.get("Origin")
            if origin != "http://127.0.0.1:8765":
                self.send_error(403, "invalid origin")
                return
            if not (self.headers.get("Content-Type") or "").startswith("application/json"):
                self.send_error(415, "application/json required")
                return
            try:
                length = int(self.headers.get("Content-Length") or "0")
            except ValueError:
                self.send_error(400, "invalid content length")
                return
            if length < 1 or length > 4096:
                self.send_error(400, "invalid request size")
                return
            try:
                payload = json.loads(self.rfile.read(length))
                blocked = payload["blocked"]
                if not isinstance(blocked, bool):
                    raise ValueError("blocked must be a boolean")
                reason = str(payload.get("reason") or "")[:240]
                entry = set_pipeline_block(self.path[len(prefix):], blocked, reason)
            except (json.JSONDecodeError, KeyError, ValueError, RuntimeError) as exc:
                self.send_error(400, str(exc))
                return
            self._send_json(entry)

        def log_message(self, format: str, *args: Any) -> None:  # noqa: A003
            return

        def _headers(self, content_type: str, status: int = 200) -> None:
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Cache-Control", "no-store")
            self.send_header("Content-Security-Policy", "default-src 'self'; style-src 'unsafe-inline' 'self'; script-src 'unsafe-inline' 'self'; connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'none'")
            self.end_headers()

        def _send_html(self, body: str) -> None:
            self._headers("text/html; charset=utf-8")
            self.wfile.write(body.encode("utf-8"))

        def _send_json(self, payload: dict[str, Any], status: int = 200) -> None:
            self._headers("application/json; charset=utf-8", status)
            self.wfile.write(json.dumps(payload).encode("utf-8"))

        def _send_stream(self) -> None:
            self.send_response(200)
            self.send_header("Content-Type", "text/event-stream; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Connection", "keep-alive")
            self.end_headers()

            version = -1
            try:
                while True:
                    version, payload = store.wait_for_update(version, timeout=15.0)
                    self.wfile.write(f"data: {json.dumps(payload)}\n\n".encode("utf-8"))
                    self.wfile.flush()
            except (BrokenPipeError, ConnectionResetError):
                return

    return Handler


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Run the New Haven local status dashboard")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--refresh-seconds", type=int, default=3)
    parser.add_argument("--repo-root", default=str(Path(__file__).resolve().parents[1]))
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    repo_root = Path(args.repo_root).resolve()
    store = SnapshotStore(repo_root, args.refresh_seconds)
    store.start()
    handler = make_handler(store)
    server = ThreadingHTTPServer(("127.0.0.1", args.port), handler)
    server_thread = threading.Thread(target=server.serve_forever, daemon=True)
    server_thread.start()

    # Watchdog: if the collector stops publishing snapshots the HTTP server would
    # otherwise keep serving stale data forever. Exit non-zero instead so the
    # supervisor (systemd Restart=on-failure) brings up a fresh process. "dead" is
    # gated well above one worst-case cycle (see DEAD_FLOOR_SECONDS) so a slow but
    # healthy collection does not trigger a restart loop.
    poll = max(1, min(5, store.refresh_seconds))
    try:
        while True:
            time.sleep(poll)
            age = store.seconds_since_update()
            if classify_freshness(age, store.refresh_seconds) == "dead":
                print(
                    f"collector stalled: no snapshot in {age:.0f}s; exiting for restart",
                    file=sys.stderr,
                )
                return 1
    except KeyboardInterrupt:
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
