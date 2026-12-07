import { useEffect, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { api } from './api/client';
import { AppShell } from './components/AppShell';
import { AuditLogPage } from './pages/AuditLogPage';
import { DashboardPage } from './pages/DashboardPage';
import { InvoiceDetailPage } from './pages/InvoiceDetailPage';
import { InvoicesListPage } from './pages/InvoicesListPage';
import { ProcessingPage } from './pages/ProcessingPage';
import { SystemInfoPage } from './pages/SystemInfoPage';
import { UploadPage } from './pages/UploadPage';

export default function App() {
  const [clerkName, setClerkName] = useState<string>(() => {
    return localStorage.getItem('invoiceguard_clerk_name') || 'M. Vance';
  });
  const [envLabel, setEnvLabel] = useState('City Council AP');

  useEffect(() => {
    localStorage.setItem('invoiceguard_clerk_name', clerkName);
  }, [clerkName]);

  useEffect(() => {
    void api.getSystemInfo()
      .then((info) => {
        const capEnv = info.environment.charAt(0).toUpperCase() + info.environment.slice(1);
        setEnvLabel(`${capEnv} • City Council AP`);
      })
      .catch(() => {});
  }, []);

  return (
    <BrowserRouter>
      <Routes>
        <Route
          path="/"
          element={
            <AppShell
              title="Accounts Payable Verification Dashboard"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <DashboardPage />
            </AppShell>
          }
        />
        <Route
          path="/upload"
          element={
            <AppShell
              title="Upload Supplier Invoice"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <UploadPage clerkName={clerkName} />
            </AppShell>
          }
        />
        <Route
          path="/processing/:id"
          element={
            <AppShell
              title="Invoice Processing"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <ProcessingPage />
            </AppShell>
          }
        />
        <Route
          path="/invoices"
          element={
            <AppShell
              title="Invoices"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <InvoicesListPage />
            </AppShell>
          }
        />
        <Route
          path="/invoices/:id"
          element={
            <AppShell
              title="Invoice Details & Verification"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <InvoiceDetailPage clerkName={clerkName} />
            </AppShell>
          }
        />
        <Route
          path="/audit"
          element={
            <AppShell
              title="Audit Log"
              subtitleBadge="Append-Only Ledger"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <AuditLogPage />
            </AppShell>
          }
        />
        <Route
          path="/settings"
          element={
            <AppShell
              title="System Info"
              environmentLabel={envLabel}
              clerkName={clerkName}
              onClerkNameChange={setClerkName}
            >
              <SystemInfoPage />
            </AppShell>
          }
        />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
