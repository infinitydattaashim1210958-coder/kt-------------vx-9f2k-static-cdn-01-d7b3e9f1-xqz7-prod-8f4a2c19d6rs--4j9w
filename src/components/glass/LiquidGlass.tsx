import React, { useCallback } from "react";
import { Search, X } from "lucide-react";

/* ============================================================================
   Swadhyay Unified Liquid Glass v3 React Component Library
   - 6 optical materials: chrome / clearMedia / softGlass / menuSheet / island / control
   - Pointer-following specular glare via CSS vars (zero re-renders on move)
   - Chromium live SVG meniscus refraction via lg-lens-* with clean CSS fallback
   - Zero blur on reading cards, PDF pages, or scripture body text
   ============================================================================ */

export type GlassMaterialVariant =
  | "chrome"
  | "clearMedia"
  | "softGlass"
  | "menuSheet";

export interface LiquidGlassSurfaceProps
  extends React.HTMLAttributes<HTMLDivElement> {
  radius?: number;
  clearMedia?: boolean;
  variant?: GlassMaterialVariant;
  optical?: boolean;
  glare?: boolean;
}

function updatePointerVars(e: React.PointerEvent<HTMLElement>) {
  const el = e.currentTarget;
  const rect = el.getBoundingClientRect();
  if (rect.width <= 0 || rect.height <= 0) return;
  const x = ((e.clientX - rect.left) / rect.width) * 100;
  const y = ((e.clientY - rect.top) / rect.height) * 100;
  el.style.setProperty("--lg-mx", `${x.toFixed(1)}%`);
  el.style.setProperty("--lg-my", `${y.toFixed(1)}%`);
}

function resetPointerVars(e: React.PointerEvent<HTMLElement>) {
  const el = e.currentTarget;
  el.style.setProperty("--lg-mx", "28%");
  el.style.setProperty("--lg-my", "10%");
}

export const LiquidGlassSurface: React.FC<LiquidGlassSurfaceProps> = ({
  radius = 22,
  clearMedia = false,
  variant,
  optical = true,
  glare = true,
  className = "",
  style,
  onPointerMove,
  onPointerLeave,
  children,
  ...rest
}) => {
  const resolvedVariant: GlassMaterialVariant =
    variant ?? (clearMedia ? "clearMedia" : "chrome");

  const surfaceCls =
    resolvedVariant === "clearMedia"
      ? "lg-clear-media lg-lens-clear"
      : resolvedVariant === "menuSheet"
        ? "lg-menu-sheet lg-lens-sheet"
        : resolvedVariant === "softGlass"
          ? "lg-soft-glass"
          : "lg-surface lg-lens-chrome";

  const handleMove = useCallback(
    (e: React.PointerEvent<HTMLDivElement>) => {
      if (glare && optical) updatePointerVars(e);
      onPointerMove?.(e);
    },
    [glare, optical, onPointerMove]
  );

  const handleLeave = useCallback(
    (e: React.PointerEvent<HTMLDivElement>) => {
      if (glare && optical) resetPointerVars(e);
      onPointerLeave?.(e);
    },
    [glare, optical, onPointerLeave]
  );

  return (
    <div
      data-lg-surface={optical ? "true" : undefined}
      data-lg-radius={radius}
      className={`${surfaceCls} ${className}`}
      style={{ borderRadius: `${radius}px`, ...style }}
      onPointerMove={handleMove}
      onPointerLeave={handleLeave}
      {...rest}
    >
      {optical && glare && <span aria-hidden="true" className="lg-specular-layer" />}
      {optical && <span aria-hidden="true" className="lg-prism-ring" />}
      <div className="relative z-[2]">{children}</div>
    </div>
  );
};

export const LiquidGlassCard: React.FC<
  LiquidGlassSurfaceProps & { softGlass?: boolean }
> = ({
  radius = 18,
  optical = true,
  softGlass = true,
  className = "",
  children,
  ...rest
}) => (
  <LiquidGlassSurface
    radius={radius}
    variant={softGlass ? "softGlass" : "chrome"}
    optical={optical}
    className={`p-4 ${className}`}
    {...rest}
  >
    {children}
  </LiquidGlassSurface>
);

export const LiquidGlassToolbar: React.FC<LiquidGlassSurfaceProps> = ({
  radius = 20,
  clearMedia = true,
  className = "",
  children,
  ...rest
}) => (
  <LiquidGlassSurface
    radius={radius}
    variant={clearMedia ? "clearMedia" : "chrome"}
    optical
    className={`px-3 py-2 ${className}`}
    {...rest}
  >
    <div className="flex flex-wrap items-center gap-2">{children}</div>
  </LiquidGlassSurface>
);

export interface LiquidGlassButtonProps
  extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: "glass" | "primary" | "subtle";
}

export const LiquidGlassButton: React.FC<LiquidGlassButtonProps> = ({
  variant = "glass",
  className = "",
  type = "button",
  children,
  ...rest
}) => {
  const variantCls =
    variant === "primary"
      ? "bg-[var(--primary)] text-[var(--on-primary)] hover:bg-[var(--primary-hover)] shadow-sm"
      : variant === "subtle"
        ? "text-[var(--text-body)] hover:bg-[var(--bg-sunken)]/70"
        : "lg-control text-[var(--text-ink)] hover:brightness-[1.04]";
  return (
    <button
      type={type}
      className={`lg-press inline-flex min-h-[38px] items-center justify-center gap-1.5 whitespace-nowrap rounded-full px-3.5 py-1.5 text-xs font-medium transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--primary)] disabled:opacity-50 ${variantCls} ${className}`}
      {...rest}
    >
      {children}
    </button>
  );
};

export const LiquidGlassIconButton: React.FC<
  React.ButtonHTMLAttributes<HTMLButtonElement> & { active?: boolean }
> = ({ active = false, className = "", type = "button", children, ...rest }) => (
  <button
    type={type}
    className={`lg-press inline-flex h-[38px] w-[38px] shrink-0 items-center justify-center rounded-full transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--primary)] disabled:opacity-45 ${
      active
        ? "bg-[var(--primary)] text-[var(--on-primary)]"
        : "lg-control text-[var(--text-ink)] hover:brightness-[1.05]"
    } ${className}`}
    {...rest}
  >
    {children}
  </button>
);

export interface LiquidGlassSearchProps {
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  className?: string;
  ariaLabel?: string;
}

export const LiquidGlassSearch: React.FC<LiquidGlassSearchProps> = ({
  value,
  onChange,
  placeholder = "Search...",
  className = "",
  ariaLabel = "Search",
}) => (
  <div
    className={`lg-control relative flex items-center rounded-full px-3.5 transition focus-within:ring-2 focus-within:ring-[var(--primary)]/40 ${className}`}
  >
    <Search className="pointer-events-none h-4 w-4 shrink-0 text-[var(--text-muted)]" />
    <input
      type="search"
      value={value}
      onChange={(e) => onChange(e.target.value)}
      placeholder={placeholder}
      aria-label={ariaLabel}
      className="h-[38px] w-full bg-transparent pl-2.5 pr-6 text-xs text-[var(--text-ink)] placeholder:text-[var(--text-muted)] focus:outline-none"
    />
    {value && (
      <button
        type="button"
        onClick={() => onChange("")}
        aria-label="Clear search"
        className="absolute right-2 rounded-full p-1 text-[var(--text-muted)] hover:bg-[var(--bg-sunken)] hover:text-[var(--text-ink)]"
      >
        <X className="h-3.5 w-3.5" />
      </button>
    )}
  </div>
);

export interface SegmentedOption<T extends string> {
  value: T;
  label: string;
}

export function LiquidGlassSegmentedControl<T extends string>({
  options,
  value,
  onChange,
  className = "",
  ariaLabel,
}: {
  options: Array<SegmentedOption<T>>;
  value: T;
  onChange: (val: T) => void;
  className?: string;
  ariaLabel?: string;
}) {
  return (
    <div
      role="tablist"
      aria-label={ariaLabel}
      className={`lg-control inline-flex items-center gap-0.5 rounded-full p-1 ${className}`}
    >
      {options.map((opt) => {
        const active = opt.value === value;
        return (
          <button
            key={opt.value}
            role="tab"
            type="button"
            aria-selected={active}
            onClick={() => onChange(opt.value)}
            className={`lg-press whitespace-nowrap rounded-full px-3 py-1.5 text-xs font-medium transition ${
              active
                ? "bg-[var(--primary)] text-[var(--on-primary)] shadow-sm"
                : "text-[var(--text-body)] hover:text-[var(--text-ink)]"
            }`}
          >
            {opt.label}
          </button>
        );
      })}
    </div>
  );
}

export interface TabBarItem<T extends string> {
  id: T;
  label: string;
  icon: React.FC<{ className?: string }>;
}

export function LiquidGlassTabBar<T extends string>({
  items,
  activeId,
  onSelect,
  className = "",
}: {
  items: Array<TabBarItem<T>>;
  activeId: T;
  onSelect: (id: T) => void;
  className?: string;
}) {
  return (
    <nav
      aria-label="Quick navigation"
      data-lg-surface="true"
      data-lg-radius="32"
      onPointerMove={updatePointerVars}
      onPointerLeave={resetPointerVars}
      className={`lg-floating-island lg-lens-chrome flex items-center justify-around gap-1 rounded-full px-2 py-1.5 ${className}`}
    >
      <span aria-hidden="true" className="lg-specular-layer" />
      <span aria-hidden="true" className="lg-prism-ring" />
      {items.map((item) => {
        const Icon = item.icon;
        const active = item.id === activeId;
        return (
          <button
            key={item.id}
            type="button"
            onClick={() => onSelect(item.id)}
            aria-current={active ? "page" : undefined}
            className={`lg-press relative z-[2] flex min-h-[44px] min-w-[52px] flex-1 flex-col items-center justify-center gap-0.5 rounded-full px-2 py-1 text-[10px] font-medium transition ${
              active
                ? "bg-[var(--primary-soft)] text-[var(--primary)] shadow-[inset_0_1px_0_var(--lg-rim-top)]"
                : "text-[var(--text-ink)]/75 hover:text-[var(--text-ink)]"
            }`}
          >
            <Icon className="h-[18px] w-[18px] shrink-0" />
            <span className="truncate">{item.label}</span>
          </button>
        );
      })}
    </nav>
  );
}

export const LiquidGlassSwitch: React.FC<{
  checked: boolean;
  onChange: (next: boolean) => void;
  label: string;
  description?: string;
}> = ({ checked, onChange, label, description }) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    onClick={() => onChange(!checked)}
    className="flex w-full items-center justify-between gap-4 rounded-[14px] border border-[var(--border-hairline)] bg-[var(--bg-sunken)]/50 px-3.5 py-3 text-left transition hover:bg-[var(--bg-sunken)]"
  >
    <span className="min-w-0">
      <span className="block text-xs font-semibold text-[var(--text-ink)]">{label}</span>
      {description && (
        <span className="mt-0.5 block text-[11px] leading-relaxed text-[var(--text-muted)]">
          {description}
        </span>
      )}
    </span>
    <span
      className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors ${
        checked ? "bg-[var(--primary)]" : "bg-[var(--border-strong)]"
      }`}
    >
      <span
        className={`inline-block h-5 w-5 transform rounded-full bg-white shadow transition-transform ${
          checked ? "translate-x-5" : "translate-x-0.5"
        }`}
      />
    </span>
  </button>
);

export const LiquidGlassDialog: React.FC<{
  open: boolean;
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}> = ({ open, title, onClose, children }) => {
  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/35 p-4 backdrop-blur-xs"
      onClick={onClose}
    >
      <LiquidGlassSurface
        radius={24}
        variant="menuSheet"
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-md p-5"
      >
        <div className="mb-3 flex items-center justify-between gap-2">
          <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)]">{title}</h2>
          <LiquidGlassIconButton onClick={onClose} aria-label="Close dialog">
            <X className="h-4 w-4" />
          </LiquidGlassIconButton>
        </div>
        {children}
      </LiquidGlassSurface>
    </div>
  );
};

export const LiquidGlassBottomSheet: React.FC<{
  open: boolean;
  onClose: () => void;
  children: React.ReactNode;
}> = ({ open, onClose, children }) => {
  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/35 backdrop-blur-xs"
      onClick={onClose}
    >
      <LiquidGlassSurface
        radius={26}
        variant="menuSheet"
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-lg rounded-b-none p-5 pb-8"
      >
        <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-[var(--border-strong)]" />
        {children}
      </LiquidGlassSurface>
    </div>
  );
};

export const LiquidGlassToast: React.FC<{
  message: string | null;
  onDismiss?: () => void;
}> = ({ message, onDismiss }) => {
  if (!message) return null;
  return (
    <LiquidGlassSurface
      radius={999}
      variant="chrome"
      role="status"
      aria-live="polite"
      className="fixed bottom-20 left-1/2 z-50 -translate-x-1/2 px-4 py-2 text-xs font-medium text-[var(--text-ink)] lg:bottom-6"
    >
      <div className="flex items-center gap-2">
        <span>{message}</span>
        {onDismiss && (
          <button
            type="button"
            onClick={onDismiss}
            aria-label="Dismiss"
            className="text-[var(--text-muted)] hover:text-[var(--text-ink)]"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        )}
      </div>
    </LiquidGlassSurface>
  );
};
