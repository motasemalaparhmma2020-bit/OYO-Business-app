import type { LucideIcon } from "lucide-react";

import { cn } from "@/lib/utils";

/** Square tile: icon above label. */
export function ServiceTile(props: {
  icon: LucideIcon;
  label: string;
  onClick?: () => void;
  compact?: boolean;
}) {
  const Icon = props.icon;
  return (
    <button
      type="button"
      onClick={props.onClick}
      className={cn(
        "flex min-w-0 flex-col items-center justify-center gap-1.5 rounded-2xl bg-card px-1 shadow-card active:scale-[0.98]",
        props.compact ? "py-2.5" : "py-4",
      )}
    >
      <Icon className={cn("text-primary-deep", props.compact ? "size-6" : "size-8")} strokeWidth={1.6} />
      <span className={cn("w-full truncate text-center font-semibold", props.compact ? "text-xs" : "text-sm")}>
        {props.label}
      </span>
    </button>
  );
}

/** Wide tile: icon beside label. */
export function ActionTile(props: {
  icon: LucideIcon;
  label: string;
  onClick: () => void;
  small?: boolean;
}) {
  const Icon = props.icon;
  return (
    <button
      type="button"
      onClick={props.onClick}
      className={cn(
        "flex min-w-0 items-center gap-2 rounded-2xl bg-card shadow-card active:scale-[0.98]",
        props.small ? "px-2 py-3" : "px-4 py-5",
      )}
    >
      <Icon className={cn("shrink-0 text-primary-deep", props.small ? "size-6" : "size-8")} strokeWidth={1.6} />
      <span className={cn("truncate font-bold", props.small ? "text-xs" : "text-base")}>{props.label}</span>
    </button>
  );
}
