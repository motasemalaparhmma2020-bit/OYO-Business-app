import type { ReactNode } from "react";

import { BottomNav, type NavTab } from "./BottomNav";

/**
 * Phone screen frame. The whole page scrolls, so nothing is cut off on short
 * screens; only the bottom nav (and a pinned footer) stay in view.
 */
export function Screen(props: {
  header: ReactNode;
  children: ReactNode;
  footer?: ReactNode;
  /** Pinned keeps the footer above the nav; flow places it after the content. */
  footerMode?: "pinned" | "flow";
  /** Leave out for screens without the bottom navigation. */
  activeTab?: NavTab;
}) {
  const pinned = props.footerMode !== "flow";
  return (
    <div className="flex min-h-dvh flex-col">
      {props.header}
      <main className="flex-1 px-4 pb-6">
        {props.children}
        {props.footer && !pinned ? <div className="no-print mt-5 space-y-2">{props.footer}</div> : null}
      </main>
      <div className="no-print sticky bottom-0 z-10">
        {props.footer && pinned ? (
          <div className="space-y-2 bg-background px-4 pb-2 pt-2">{props.footer}</div>
        ) : null}
        {props.activeTab ? <BottomNav active={props.activeTab} /> : null}
      </div>
    </div>
  );
}
