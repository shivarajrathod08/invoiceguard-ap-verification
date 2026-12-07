import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { HealthResponse, SystemInfoResponse } from '../types/invoice';

export function SystemInfoPage() {
  const [info, setInfo] = useState<SystemInfoResponse | null>(null);
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void Promise.all([api.getSystemInfo(), api.getHealth()])
      .then(([sysData, healthData]) => {
        setInfo(sysData);
        setHealth(healthData);
      })
      .catch((e) => {
        setError(e instanceof Error ? e.message : 'Unable to fetch system configuration.');
      });
  }, []);

  if (error) {
    return (
      <div className="bg-error-container border border-error/40 text-on-error-container rounded-xl p-6 text-[13px]">
        {error}
      </div>
    );
  }

  if (!info || !health) {
    return (
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {Array.from({ length: 4 }).map((_, i) => (
          <div key={i} className="h-64 bg-surface-container-lowest border border-outline-variant rounded-xl animate-pulse" />
        ))}
      </div>
    );
  }

  return (
    <div className="space-y-8">
      <div>
        <h2 className="text-[28px] font-semibold tracking-tight text-on-surface">
          Settings &amp; System Information
        </h2>
        <p className="mt-1.5 text-[15px] text-on-surface-variant">
          Read-only runtime configuration, system health telemetry, validation policies, and municipal compliance guardrails.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Card 1: AI Configuration */}
        <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between gap-4 pb-4 border-b border-outline-variant">
              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-lg bg-surface-container-low text-primary flex items-center justify-center">
                  <span className="material-symbols-outlined !text-[18px]">smart_toy</span>
                </div>
                <h3 className="text-[16px] font-semibold text-on-surface">AI Extraction Configuration Status</h3>
              </div>
              <span
                className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full border text-[11px] font-semibold ${
                  info.geminiConfigured
                    ? 'bg-primary-fixed border-primary-fixed-dim text-on-primary-fixed-variant'
                    : 'bg-error-container border-error text-on-error-container'
                }`}
              >
                <span className={`w-1.5 h-1.5 rounded-full ${info.geminiConfigured ? 'bg-primary' : 'bg-error'}`} />
                {info.geminiConfigured ? 'Configured' : 'Not Configured'}
              </span>
            </div>

            <dl className="divide-y divide-outline-variant/60 mt-2">
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Gemini Model</dt>
                <dd className="text-[14px] font-medium text-on-surface font-mono">{info.geminiModel}</dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Server API Key Status</dt>
                <dd className="text-[14px] font-medium text-on-surface">
                  {info.geminiConfigured ? 'Configured (server-side only)' : 'Missing GEMINI_API_KEY'}
                </dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Structured JSON Schema Enforcement</dt>
                <dd className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-surface-container-low border border-outline-variant text-[12px] font-medium text-on-surface">
                  {info.structuredJsonSchemaEnabled ? 'Enabled' : 'Disabled'}
                </dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Untrusted Input Isolation</dt>
                <dd className="inline-flex items-center px-2.5 py-0.5 rounded-full bg-surface-container-low border border-outline-variant text-[12px] font-medium text-on-surface">
                  {info.untrustedInputIsolationEnabled ? 'Enabled' : 'Disabled'}
                </dd>
              </div>
            </dl>
          </div>
        </section>

        {/* Card 2: Health & Database */}
        <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between gap-4 pb-4 border-b border-outline-variant">
              <div className="flex items-center gap-2.5">
                <div className="w-8 h-8 rounded-lg bg-surface-container-low text-primary flex items-center justify-center">
                  <span className="material-symbols-outlined !text-[18px]">monitor_heart</span>
                </div>
                <h3 className="text-[16px] font-semibold text-on-surface">System Health &amp; Database Status</h3>
              </div>
              <span
                className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full border text-[11px] font-semibold ${
                  health.status === 'UP'
                    ? 'bg-primary-fixed border-primary-fixed-dim text-on-primary-fixed-variant'
                    : 'bg-error-container border-error text-on-error-container'
                }`}
              >
                <span className={`w-1.5 h-1.5 rounded-full ${health.status === 'UP' ? 'bg-primary' : 'bg-error'}`} />
                {health.status}
              </span>
            </div>

            <dl className="divide-y divide-outline-variant/60 mt-2">
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Backend API Status</dt>
                <dd className="text-[14px] font-medium text-on-surface">Online (Operational)</dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">PostgreSQL Connection</dt>
                <dd className="text-[14px] font-medium text-on-surface">{info.databaseStatus}</dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Flyway Migration Version</dt>
                <dd className="text-[14px] font-medium text-on-surface font-mono">{info.flywayMigrationVersion}</dd>
              </div>
            </dl>
          </div>

          <div className="mt-4 p-4 rounded-lg bg-surface-container-low border border-outline-variant flex items-start gap-3">
            <span className="material-symbols-outlined !text-[20px] text-primary shrink-0 mt-0.5">info</span>
            <div className="space-y-1">
              <span className="text-[12px] font-semibold text-on-surface">Active Storage Mode Notice</span>
              <p className="text-[13px] text-on-surface-variant">{info.storageNotice}</p>
            </div>
          </div>
        </section>

        {/* Card 3: Document & Validation Rules */}
        <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6">
          <div className="flex items-center gap-2.5 pb-4 border-b border-outline-variant">
            <div className="w-8 h-8 rounded-lg bg-surface-container-low text-primary flex items-center justify-center">
              <span className="material-symbols-outlined !text-[18px]">policy</span>
            </div>
            <h3 className="text-[16px] font-semibold text-on-surface">Document &amp; Validation Rules Policy</h3>
          </div>

          <dl className="divide-y divide-outline-variant/60 mt-2">
            <div className="py-3.5 flex items-center justify-between gap-4">
              <dt className="text-[14px] text-on-surface-variant shrink-0">Supported Formats</dt>
              <dd className="text-[14px] font-medium text-on-surface text-right">
                {info.supportedFormats.join(', ')}
              </dd>
            </div>
            <div className="py-3.5 flex items-center justify-between gap-4">
              <dt className="text-[14px] text-on-surface-variant shrink-0">Maximum Upload Size</dt>
              <dd className="text-[14px] font-medium text-on-surface text-right">{info.maxUploadMb} MB</dd>
            </div>
            <div className="py-3.5 flex flex-col sm:flex-row sm:items-start sm:justify-between gap-1 sm:gap-6">
              <dt className="text-[14px] text-on-surface-variant shrink-0">Monetary Precision</dt>
              <dd className="text-[13px] font-medium text-on-surface sm:text-right">
                {info.monetaryPrecisionPolicy}
              </dd>
            </div>
            <div className="py-3.5 flex flex-col sm:flex-row sm:items-start sm:justify-between gap-1 sm:gap-6">
              <dt className="text-[14px] text-on-surface-variant shrink-0">Duplicate Detection Policy</dt>
              <dd className="text-[13px] font-medium text-on-surface sm:text-right">
                {info.duplicateDetectionPolicy}
              </dd>
            </div>
          </dl>
        </section>

        {/* Card 4: Application Metadata */}
        <section className="bg-surface-container-lowest border border-outline-variant rounded-xl p-6 flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2.5 pb-4 border-b border-outline-variant">
              <div className="w-8 h-8 rounded-lg bg-surface-container-low text-primary flex items-center justify-center">
                <span className="material-symbols-outlined !text-[18px]">verified_user</span>
              </div>
              <h3 className="text-[16px] font-semibold text-on-surface">Application Metadata &amp; Compliance Notice</h3>
            </div>

            <dl className="divide-y divide-outline-variant/60 mt-2">
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Application Version</dt>
                <dd className="text-[14px] font-medium text-on-surface">
                  {info.applicationName} v{info.version}
                </dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">Environment</dt>
                <dd className="text-[14px] font-medium text-on-surface capitalize">
                  {info.environment} • City Council AP
                </dd>
              </div>
              <div className="py-3.5 flex items-center justify-between gap-4">
                <dt className="text-[14px] text-on-surface-variant">API Documentation</dt>
                <dd className="text-[14px] font-medium">
                  <a href="/swagger-ui.html" target="_blank" rel="noreferrer" className="text-primary hover:underline">
                    OpenAPI / Swagger UI
                  </a>
                </dd>
              </div>
            </dl>
          </div>

          <div className="mt-4 p-4 rounded-lg bg-tertiary-fixed border border-tertiary-fixed-dim flex items-start gap-3">
            <span className="material-symbols-outlined !text-[20px] text-on-tertiary-fixed-variant shrink-0 mt-0.5">
              gavel
            </span>
            <div className="space-y-1">
              <span className="text-[12px] font-semibold text-on-tertiary-fixed">Municipal AP Guardrail</span>
              <p className="text-[13px] text-on-tertiary-fixed-variant">{info.guardrailNotice}</p>
            </div>
          </div>
        </section>
      </div>
    </div>
  );
}
