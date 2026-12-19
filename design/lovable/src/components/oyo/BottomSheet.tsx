import type { ReactNode } from "react";

import { Drawer, DrawerContent, DrawerDescription, DrawerTitle } from "@/components/ui/drawer";

export function BottomSheet(props: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description?: string;
  children: ReactNode;
}) {
  return (
    <Drawer open={props.open} onOpenChange={props.onOpenChange} shouldScaleBackground={false}>
      <DrawerContent className="mx-auto max-w-[480px] rounded-t-3xl border-0 bg-card">
        <div dir="rtl" className="px-4 pb-6 pt-3">
          <DrawerTitle className="text-lg font-bold">{props.title}</DrawerTitle>
          <DrawerDescription className={props.description ? "mt-1 text-sm" : "sr-only"}>
            {props.description ?? props.title}
          </DrawerDescription>
          <div className="mt-3">{props.children}</div>
        </div>
      </DrawerContent>
    </Drawer>
  );
}

/** A list of choices inside a sheet. */
export function SheetOptions<T extends string>(props: {
  options: { value: T; label: string; hint?: string }[];
  value: T;
  onSelect: (value: T) => void;
}) {
  return (
    <div className="divide-y divide-border">
      {props.options.map((o) => (
        <button
          key={o.value}
          type="button"
          onClick={() => props.onSelect(o.value)}
          className="flex w-full items-center justify-between py-3.5 text-start"
        >
          <span className={o.value === props.value ? "font-bold text-primary" : "font-medium"}>
            {o.label}
          </span>
          {o.hint ? <span className="text-sm text-muted-foreground" dir="ltr">{o.hint}</span> : null}
        </button>
      ))}
    </div>
  );
}
