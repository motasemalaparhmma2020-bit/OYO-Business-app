import { useRouter } from "@tanstack/react-router";
import { ArrowLeft, ArrowRight, Bell, Headset } from "lucide-react";
import type { ReactNode } from "react";

import { comingSoon } from "./comingSoon";
import { Logo } from "./Logo";

export function IconButton(props: { label: string; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-label={props.label}
      onClick={props.onClick}
      className="flex size-11 items-center justify-center rounded-xl bg-card text-foreground shadow-card active:scale-95"
    >
      {props.children}
    </button>
  );
}

function useBack() {
  const router = useRouter();
  return () => {
    if (window.history.length > 1) router.history.back();
    else void router.navigate({ to: "/" });
  };
}

/** Light header: title and subtitle at the start, support, alerts and logo at the end. */
export function PageHeader(props: {
  title: string;
  subtitle?: ReactNode;
  back?: boolean;
  /** Replaces the default support, alerts and logo block. */
  actions?: ReactNode;
  children?: ReactNode;
}) {
  const goBack = useBack();
  const router = useRouter();
  return (
    <header className="px-4 pb-3 pt-4">
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-start gap-2">
          {props.back ? (
            <button type="button" aria-label="رجوع" onClick={goBack} className="mt-1 shrink-0 p-1">
              <ArrowRight className="size-6" />
            </button>
          ) : null}
          <div className="min-w-0">
            <h1 className="text-2xl font-bold leading-tight">{props.title}</h1>
            {props.subtitle ? (
              <div className="mt-1 text-sm text-muted-foreground">{props.subtitle}</div>
            ) : null}
          </div>
        </div>
        {props.actions ?? (
          <div className="flex shrink-0 flex-col items-end gap-1.5">
            <div className="flex gap-2">
              <IconButton label="الدعم" onClick={() => comingSoon("الدعم")}>
                <Headset className="size-5" />
              </IconButton>
              <IconButton label="الإشعارات" onClick={() => void router.navigate({ to: "/notifications" })}>
                <Bell className="size-5" />
              </IconButton>
            </div>
            <Logo />
          </div>
        )}
      </div>
      {props.children}
    </header>
  );
}

/** Blue header used by the selling flow. */
export function BlueHeader(props: { title: string; icon: ReactNode; back?: boolean }) {
  const goBack = useBack();
  return (
    <header className="bg-gradient-primary px-4 pt-3 text-primary-foreground">
      <div className="text-center text-sm font-semibold" dir="ltr">
        OYO Business OS
      </div>
      <div className="mt-2 flex items-center justify-between">
        <div className="flex items-center gap-2">
          {props.icon}
          <h1 className="text-xl font-bold">{props.title}</h1>
        </div>
        {props.back === false ? null : (
          <button type="button" aria-label="رجوع" onClick={goBack} className="p-1">
            <ArrowLeft className="size-6" />
          </button>
        )}
      </div>
      <div className="-mx-4 mt-3 h-4 rounded-t-3xl bg-background" />
    </header>
  );
}

/** Body of a screen that uses the blue header. */
export function BlueBody({ children }: { children: ReactNode }) {
  return <div className="pt-1">{children}</div>;
}
