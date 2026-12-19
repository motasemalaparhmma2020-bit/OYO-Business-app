import { createFileRoute } from "@tanstack/react-router";
import {
  Bell, CalendarClock, Check, CheckCheck, ChevronDown, CloudOff, CloudUpload, FilePlus2, Info, ListFilter, Package,
  type LucideIcon,
} from "lucide-react";
import { useState } from "react";

import { BlueBody, BlueHeader, BottomSheet, EmptyState, Panel, Screen, SheetOptions } from "@/components/oyo";
import { NOTICES } from "@/data/demo";
import {
  agoLabel, applyRead, filterNotices, noticeCounts, type NoticeFilter, type NoticeKind,
} from "@/domain/notifications";
import { cn } from "@/lib/utils";
import { markNoticesRead } from "@/state/actions";
import { useAppState } from "@/state/store";

export const Route = createFileRoute("/notifications")({
  head: () => ({
    meta: [
      { title: "الإشعارات | OYO Business OS" },
      { name: "description", content: "تنبيهات المخزون والمبيعات والمزامنة والنسخ الاحتياطي." },
      { property: "og:title", content: "الإشعارات | OYO Business OS" },
      { property: "og:description", content: "تنبيهات المخزون والمبيعات والمزامنة والنسخ الاحتياطي." },
    ],
  }),
  component: Notifications,
});

const KIND: Record<NoticeKind, { label: string; icon: LucideIcon; text: string; border: string; soft: string; tint: string }> = {
  stock: { label: "مخزون", icon: Package, text: "text-destructive", border: "border-destructive", soft: "bg-destructive/10", tint: "bg-destructive/5" },
  sales: { label: "مبيعات", icon: FilePlus2, text: "text-primary", border: "border-primary", soft: "bg-primary-soft", tint: "bg-card" },
  sync: { label: "مزامنة", icon: CloudOff, text: "text-warning", border: "border-warning", soft: "bg-warning-soft", tint: "bg-warning-soft/50" },
  backup: { label: "نسخ احتياطي", icon: CloudUpload, text: "text-success", border: "border-success", soft: "bg-success-soft", tint: "bg-success-soft/40" },
  expiry: { label: "صلاحية", icon: CalendarClock, text: "text-warning", border: "border-warning", soft: "bg-warning-soft", tint: "bg-card" },
};

const FILTERS: { value: NoticeFilter; label: string }[] = [
  { value: "all", label: "جميع الإشعارات" },
  { value: "unread", label: "غير المقروءة" },
  ...(Object.keys(KIND) as NoticeKind[]).map((k) => ({ value: k, label: KIND[k].label })),
];

function Notifications() {
  const readIds = useAppState((s) => s.readNotices);
  const [filter, setFilter] = useState<NoticeFilter>("all");
  const [filterOpen, setFilterOpen] = useState(false);

  const notices = applyRead(NOTICES, readIds);
  const counts = noticeCounts(notices);
  const shown = filterNotices(notices, filter);

  return (
    <Screen activeTab="home" header={<BlueHeader title="الإشعارات" icon={<Bell className="size-6" />} />}>
      <BlueBody>
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setFilterOpen(true)}
            className="flex h-11 min-w-0 flex-1 items-center gap-2 rounded-2xl border border-border bg-card px-3 text-sm font-semibold"
          >
            <ListFilter className="size-5 shrink-0 text-primary" />
            <span className="min-w-0 flex-1 truncate text-start">{FILTERS.find((f) => f.value === filter)?.label}</span>
            <ChevronDown className="size-4 shrink-0" />
          </button>
          <button
            type="button"
            disabled={counts.unread === 0}
            onClick={() => markNoticesRead(notices.map((n) => n.id))}
            className="flex h-11 shrink-0 items-center gap-1.5 rounded-2xl bg-primary px-3 text-sm font-bold text-primary-foreground disabled:opacity-50"
          >
            <CheckCheck className="size-5" />
            تحديد الكل كمقروء
          </button>
        </div>

        {shown.length === 0 ? <EmptyState title="لا توجد إشعارات في هذا التصنيف" /> : null}
        <ul className="mt-3 space-y-3">
          {shown.map((n) => {
            const k = KIND[n.kind];
            return (
              <li key={n.id}>
                <button
                  type="button"
                  onClick={() => markNoticesRead([n.id])}
                  className={cn(
                    "flex w-full items-start gap-3 rounded-2xl border-s-4 p-3 text-start shadow-card",
                    k.border,
                    n.read ? "bg-card" : k.tint,
                  )}
                >
                  <span className={cn("flex size-12 shrink-0 items-center justify-center rounded-xl", k.soft, k.text)}>
                    <k.icon className="size-6" strokeWidth={1.8} />
                  </span>
                  <span className="min-w-0 flex-1">
                    <span className="flex items-center justify-between gap-2">
                      <span className={cn("rounded-full px-2 py-0.5 text-xs font-bold", k.soft, k.text)}>{k.label}</span>
                      <span className="flex shrink-0 items-center gap-1.5 text-xs text-muted-foreground">
                        {agoLabel(n.minutesAgo)}
                        {n.read ? (
                          <Check className="size-4" aria-label="مقروء" />
                        ) : (
                          <span className="size-2.5 rounded-full bg-primary" role="img" aria-label="غير مقروء" />
                        )}
                      </span>
                    </span>
                    <span className={cn("mt-1.5 block", n.read ? "font-semibold" : "font-bold")}>{n.title}</span>
                    <span className="mt-0.5 block text-sm text-muted-foreground">{n.body}</span>
                  </span>
                </button>
              </li>
            );
          })}
        </ul>

        <Panel className="mt-4 flex flex-wrap items-center gap-2 p-3 text-sm">
          <span className="flex items-center gap-1.5 rounded-full bg-primary-soft px-3 py-1 font-semibold text-primary">
            <span className="size-2 rounded-full bg-primary" />
            غير مقروءة: <span dir="ltr">{counts.unread}</span>
          </span>
          <span className="flex items-center gap-1.5 rounded-full bg-muted px-3 py-1 text-muted-foreground">
            <Check className="size-4" />
            مقروءة: <span dir="ltr">{counts.read}</span>
          </span>
          <span className="ms-auto flex items-center gap-1.5 font-semibold">
            إجمالي الإشعارات: <span dir="ltr">{counts.total}</span>
            <Info className="size-4 text-primary" />
          </span>
        </Panel>
        <p className="mt-3 text-center text-xs text-muted-foreground">
          إشعارات تجريبية: المزامنة والنسخ الاحتياطي غير مفعّلين بعد
        </p>
      </BlueBody>

      <BottomSheet open={filterOpen} onOpenChange={setFilterOpen} title="تصفية الإشعارات">
        <SheetOptions
          options={FILTERS}
          value={filter}
          onSelect={(f) => {
            setFilter(f);
            setFilterOpen(false);
          }}
        />
      </BottomSheet>
    </Screen>
  );
}
