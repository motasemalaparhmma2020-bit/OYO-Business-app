import { createFileRoute } from "@tanstack/react-router";
import {
  ArrowDownToLine, ArrowUpFromLine, Box, Building2, CalendarDays, ChartNoAxesColumn, ChevronDown,
  SlidersHorizontal, SquareArrowOutUpRight, Store, Truck, Users, type LucideIcon,
} from "lucide-react";
import { useState } from "react";

import {
  BigButton, BottomSheet, Chip, comingSoon, EmptyState, Money, PageHeader, Panel, Screen, SheetOptions,
  TXN_ICONS,
} from "@/components/oyo";
import { DEMO_TODAY, OPENING_BALANCE, TRANSACTIONS } from "@/data/demo";
import { dayLabel, formatDay, formatTime } from "@/domain/dates";
import { filterTxns, withBalances, type TxnFilter } from "@/domain/transactions";
import type { Txn } from "@/domain/types";

export const Route = createFileRoute("/transactions")({
  head: () => ({
    meta: [
      { title: "آخر العمليات التجارية | OYO Business OS" },
      { name: "description", content: "سجل المبيعات والمشتريات وسندات القبض والصرف مع الرصيد بعد كل عملية." },
      { property: "og:title", content: "آخر العمليات التجارية | OYO Business OS" },
      { property: "og:description", content: "سجل المبيعات والمشتريات وسندات القبض والصرف مع الرصيد بعد كل عملية." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Transactions,
});

const KINDS: { value: TxnFilter["kind"]; label: string; icon?: LucideIcon }[] = [
  { value: "all", label: "الكل" },
  { value: "sale", label: "مبيعات", icon: ChartNoAxesColumn },
  { value: "purchase", label: "مشتريات", icon: Box },
  { value: "receipt", label: "قبض", icon: ArrowDownToLine },
  { value: "payment", label: "صرف", icon: ArrowUpFromLine },
];

const PARTY_ICONS: Record<Txn["partyKind"], LucideIcon> = {
  branch: Store,
  company: Building2,
  customer: Users,
  supplier: Truck,
};

const ALL = withBalances(TRANSACTIONS, OPENING_BALANCE);
const DEFAULT_FILTER: TxnFilter = { kind: "all", from: "2026-12-01", to: DEMO_TODAY, direction: "all" };

function Transactions() {
  const [filter, setFilter] = useState<TxnFilter>(DEFAULT_FILTER);
  const [sheet, setSheet] = useState<"dates" | "filter" | null>(null);
  const list = filterTxns(ALL, filter);
  const headerBtn = "flex h-11 items-center gap-1.5 rounded-xl bg-card px-3 text-sm font-semibold shadow-card";

  return (
    <Screen
      activeTab="home"
      header={
        <PageHeader
          back
          title="آخر العمليات التجارية"
          actions={
            <div className="flex shrink-0 gap-2">
              <button type="button" className={headerBtn} onClick={() => setSheet("filter")}>
                <SlidersHorizontal className="size-4" />
                فلتر
              </button>
              <button type="button" className={headerBtn} onClick={() => comingSoon("التصدير")}>
                <SquareArrowOutUpRight className="size-4" />
                تصدير
              </button>
            </div>
          }
        >
          <div className="no-scrollbar -mx-4 mt-3 flex gap-2 overflow-x-auto px-4 py-1">
            {KINDS.map((k) => (
              <Chip key={k.value} active={filter.kind === k.value} onClick={() => setFilter({ ...filter, kind: k.value })}>
                {k.icon ? <k.icon className="size-4" /> : null}
                {k.label}
              </Chip>
            ))}
          </div>
          <button
            type="button"
            onClick={() => setSheet("dates")}
            className="mt-2 flex h-12 w-full items-center gap-2 rounded-2xl bg-card px-4 shadow-card"
          >
            <CalendarDays className="size-5 text-primary" />
            <span className="flex-1 text-start text-sm font-medium">
              من <span dir="ltr">{filter.from ? formatDay(filter.from) : "البداية"}</span> إلى{" "}
              <span dir="ltr">{filter.to ? formatDay(filter.to) : "الآن"}</span>
            </span>
            <ChevronDown className="size-4 text-muted-foreground" />
          </button>
        </PageHeader>
      }
    >
      {list.length === 0 ? <EmptyState title="لا توجد عمليات ضمن هذا التحديد" /> : null}
      <div className="space-y-3">
        {list.map((t) => {
          const Icon = TXN_ICONS[t.kind];
          const PartyIcon = PARTY_ICONS[t.partyKind];
          return (
            <Panel key={t.id} className="px-4">
              <div className="flex items-center gap-3 py-3">
                <Icon className="size-8 shrink-0 text-primary-deep" strokeWidth={1.6} />
                <div className="min-w-0 flex-1">
                  <div className="truncate text-base font-bold">{t.title}</div>
                  <div className="text-xs text-muted-foreground">
                    {dayLabel(t.date, DEMO_TODAY)} · {formatTime(t.date)}
                  </div>
                </div>
                <Money value={t.amount} signed tone={t.amount < 0 ? "out" : "in"} className="text-lg" />
              </div>
              <div className="flex items-center gap-2 border-t border-border py-2.5 text-sm">
                <PartyIcon className="size-5 shrink-0 text-primary-deep" strokeWidth={1.6} />
                <span className="min-w-0 flex-1 truncate">{t.party}</span>
                <span className="text-xs text-muted-foreground">الرصيد بعد العملية</span>
                <Money value={t.balanceAfter} />
              </div>
            </Panel>
          );
        })}
      </div>

      <BottomSheet open={sheet === "dates"} onOpenChange={(o) => setSheet(o ? "dates" : null)} title="الفترة">
        <div className="grid grid-cols-2 gap-3">
          <label className="text-sm font-medium">
            من
            <input
              type="date"
              value={filter.from}
              onChange={(e) => setFilter({ ...filter, from: e.target.value })}
              className="mt-1 h-12 w-full rounded-xl border border-border bg-background px-3"
            />
          </label>
          <label className="text-sm font-medium">
            إلى
            <input
              type="date"
              value={filter.to}
              onChange={(e) => setFilter({ ...filter, to: e.target.value })}
              className="mt-1 h-12 w-full rounded-xl border border-border bg-background px-3"
            />
          </label>
        </div>
        <BigButton className="mt-4" onClick={() => setSheet(null)}>
          عرض النتائج
        </BigButton>
      </BottomSheet>
      <BottomSheet open={sheet === "filter"} onOpenChange={(o) => setSheet(o ? "filter" : null)} title="اتجاه العملية">
        <SheetOptions
          options={[
            { value: "all", label: "الكل" },
            { value: "in", label: "وارد (قبض ومبيعات)" },
            { value: "out", label: "صادر (صرف ومشتريات ومرتجعات)" },
          ]}
          value={filter.direction}
          onSelect={(direction) => {
            setFilter({ ...filter, direction });
            setSheet(null);
          }}
        />
      </BottomSheet>
    </Screen>
  );
}
