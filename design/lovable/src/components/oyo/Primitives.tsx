import type { ButtonHTMLAttributes, HTMLAttributes, ReactNode } from "react";

import { CURRENCY, formatAmount } from "@/domain/money";
import { cn } from "@/lib/utils";

export function Panel({ className, ...rest }: HTMLAttributes<HTMLDivElement>) {
  return <div className={cn("rounded-2xl bg-card shadow-card", className)} {...rest} />;
}

export function SectionTitle(props: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className="mb-2 mt-5 flex items-center justify-between">
      <h2 className="text-lg font-bold">{props.children}</h2>
      {props.action}
    </div>
  );
}

export function BigButton({
  className,
  variant = "primary",
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: "primary" | "outline" }) {
  return (
    <button
      type="button"
      className={cn(
        "flex h-13 w-full items-center justify-center gap-2 rounded-2xl text-lg font-bold transition active:scale-[0.99] disabled:opacity-50",
        variant === "primary"
          ? "bg-primary text-primary-foreground shadow-fab"
          : "border border-border bg-card text-foreground shadow-card",
        className,
      )}
      {...rest}
    />
  );
}

export function Chip(props: { active: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      onClick={props.onClick}
      className={cn(
        "flex shrink-0 items-center gap-1.5 rounded-full px-3.5 py-2 text-sm font-semibold shadow-card",
        props.active ? "bg-primary text-primary-foreground" : "bg-card text-foreground",
      )}
    >
      {props.children}
    </button>
  );
}

const toneClass = {
  default: "text-foreground",
  in: "text-success",
  out: "text-destructive",
  deep: "text-primary-deep",
  inverse: "text-primary-foreground",
} as const;

/** Amount with the currency label. `signed` prefixes + or - from the value. */
export function Money(props: {
  value: number;
  tone?: keyof typeof toneClass;
  signed?: boolean;
  className?: string;
}) {
  const sign = props.signed ? (props.value < 0 ? "- " : "+ ") : props.value < 0 ? "-" : "";
  return (
    <span className={cn("whitespace-nowrap font-bold", toneClass[props.tone ?? "default"], props.className)}>
      <span dir="ltr">
        {sign}
        {formatAmount(props.value)}
      </span>{" "}
      <span className="text-[0.75em] font-medium">{CURRENCY}</span>
    </span>
  );
}

export function EmptyState(props: { title: string; children?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-3 py-12 text-center">
      <p className="text-muted-foreground">{props.title}</p>
      {props.children}
    </div>
  );
}
