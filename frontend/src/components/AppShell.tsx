import { useState, type ReactNode } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';

interface AppShellProps {
  title: string;
  subtitleBadge?: string;
  environmentLabel?: string;
  clerkName: string;
  onClerkNameChange: (name: string) => void;
  children: ReactNode;
}

const NAV_ITEMS = [
  { to: '/', label: 'Dashboard', icon: 'dashboard', end: true },
  { to: '/upload', label: 'Upload Invoice', icon: 'upload_file', end: false },
  { to: '/invoices', label: 'Invoices', icon: 'receipt_long', end: false },
  { to: '/audit', label: 'Audit Log', icon: 'history', end: false },
  { to: '/settings', label: 'System Info', icon: 'info', end: false },
];

export function AppShell({
  title,
  subtitleBadge,
  environmentLabel = 'City Council AP',
  clerkName,
  onClerkNameChange,
  children,
}: AppShellProps) {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [editingClerk, setEditingClerk] = useState(false);
  const location = useLocation();

  const initials = clerkName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? '')
    .join('') || 'AP';

  const sidebarContent = (
    <div className="flex flex-col justify-between h-full">
      <div>
        <Link
          to="/"
          onClick={() => setMobileMenuOpen(false)}
          className="flex items-center gap-3 px-2 py-3 mb-6"
        >
          <div className="w-9 h-9 rounded-lg bg-primary-container flex items-center justify-center text-on-primary shrink-0">
            <span className="material-symbols-outlined" style={{ fontVariationSettings: "'FILL' 1" }}>
              verified_user
            </span>
          </div>
          <div>
            <div className="text-[18px] font-bold tracking-tight text-primary leading-tight">
              InvoiceGuard
            </div>
            <div className="text-[12px] font-medium text-on-surface-variant">
              Municipal AP Verification
            </div>
          </div>
        </Link>

        <nav aria-label="Primary Navigation" className="space-y-1">
          {NAV_ITEMS.map((item) => {
            const isProcessingInvoice =
              item.to === '/invoices' && location.pathname.startsWith('/processing');
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={() => setMobileMenuOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 px-3 py-2.5 rounded-lg text-[14px] transition-colors duration-150 ${
                    isActive || isProcessingInvoice
                      ? 'bg-primary-fixed text-primary font-bold'
                      : 'text-on-surface-variant font-medium hover:bg-surface-container-low hover:text-on-surface'
                  }`
                }
              >
                <span className="material-symbols-outlined">{item.icon}</span>
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>
      </div>

      <div className="pt-4 border-t border-outline-variant">
        {editingClerk ? (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              setEditingClerk(false);
            }}
            className="px-2 py-1.5 space-y-2"
          >
            <label className="block text-[11px] font-semibold uppercase tracking-wide text-on-surface-variant">
              Active Clerk Identity
            </label>
            <input
              type="text"
              value={clerkName}
              onChange={(e) => onClerkNameChange(e.target.value)}
              className="w-full h-8 px-2.5 text-[13px] rounded border border-outline-variant bg-surface-container-lowest focus:outline-none focus:ring-2 focus:ring-primary-container"
              autoFocus
            />
            <button
              type="submit"
              className="w-full py-1 rounded bg-primary-container text-on-primary text-[12px] font-medium hover:bg-primary"
            >
              Done
            </button>
          </form>
        ) : (
          <button
            type="button"
            onClick={() => setEditingClerk(true)}
            title="Click to change active clerk name for audit attribution"
            className="w-full flex items-center gap-3 px-2 py-2 rounded-lg hover:bg-surface-container-low transition-colors text-left"
          >
            <div className="w-8 h-8 rounded-full bg-secondary-container text-on-secondary-container flex items-center justify-center text-[12px] font-semibold shrink-0">
              {initials}
            </div>
            <div className="min-w-0 flex-1">
              <p className="text-[14px] font-medium text-on-surface truncate">{clerkName}</p>
              <p className="text-[12px] text-on-surface-variant truncate">Senior AP Clerk • Edit</p>
            </div>
          </button>
        )}
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-surface text-on-surface">
      {/* Desktop Left Sidebar */}
      <aside className="hidden lg:flex fixed inset-y-0 left-0 w-60 flex-col justify-between p-4 z-40 bg-surface-container-lowest border-r border-outline-variant">
        {sidebarContent}
      </aside>

      {/* Mobile Drawer */}
      {mobileMenuOpen && (
        <div className="lg:hidden fixed inset-0 z-50 flex">
          <div
            className="fixed inset-0 bg-on-surface/40"
            onClick={() => setMobileMenuOpen(false)}
          />
          <aside className="relative w-64 max-w-[80vw] bg-surface-container-lowest border-r border-outline-variant p-4 z-10">
            {sidebarContent}
          </aside>
        </div>
      )}

      {/* Main Workspace */}
      <div className="lg:pl-60 flex flex-col min-h-screen">
        <header className="bg-surface-container-lowest border-b border-outline-variant px-6 lg:px-8 py-4 flex flex-wrap justify-between items-center gap-4 sticky top-0 z-30">
          <div className="flex items-center gap-3">
            <button
              type="button"
              aria-label="Open Navigation"
              onClick={() => setMobileMenuOpen(true)}
              className="lg:hidden p-2 rounded-lg border border-outline-variant text-on-surface-variant hover:bg-surface-container-low"
            >
              <span className="material-symbols-outlined">menu</span>
            </button>
            <h1 className="text-[20px] sm:text-[24px] font-semibold tracking-tight text-on-surface">
              {title}
            </h1>
            {subtitleBadge && (
              <span className="hidden sm:inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-surface-container-low text-primary border border-outline-variant">
                <span className="w-1.5 h-1.5 rounded-full bg-primary-container" />
                {subtitleBadge}
              </span>
            )}
          </div>

          <div className="flex items-center gap-3">
            <span className="hidden sm:inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-surface-container-low border border-outline-variant text-[12px] font-medium text-on-surface-variant">
              <span className="w-2 h-2 rounded-full bg-primary-container" />
              {environmentLabel}
            </span>
            <Link
              to="/upload"
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-primary-container text-on-primary text-[14px] font-medium hover:bg-primary transition-colors duration-150"
            >
              <span className="material-symbols-outlined !text-[18px]">upload_file</span>
              <span>Upload Invoice</span>
            </Link>
          </div>
        </header>

        <main className="flex-1 p-6 lg:p-8 max-w-[1600px] w-full mx-auto">{children}</main>
      </div>
    </div>
  );
}
