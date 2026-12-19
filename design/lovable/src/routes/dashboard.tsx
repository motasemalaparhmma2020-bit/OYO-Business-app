import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import {
  ArrowDown, ArrowUp, Bell, Boxes, Calculator, Calendar, ChartNoAxesColumn, ChevronDown, CircleCheck, Coins, Landmark,
  LayoutGrid, Package, Settings, ShoppingCart, Store, Truck, UserRound, UsersRound, Wallet, Zap, type LucideIcon,
} from "lucide-react";
import { useState } from "react";

import { BottomSheet, comingSoon, Money, Panel, Screen, SectionTitle, SheetOptions } from "@/components/oyo";
import { BRANCHES, DASHBOARD, DEMO_TODAY, DEMO_USER, FINANCE_TODAY, NOTICES, STOCK_SUMMARY, WEEK_SALES } from "@/data/demo";
import { applyRead, noticeCounts } from "@/domain/notifications";
import { percentChange, percentOf, sum } from "@/domain/stats";
import { cn } from "@/lib/utils";
import { setBranch } from "@/state/actions";
import { useAppState } from "@/state/store";

export const Route = createFileRoute("/dashboard")({
  head: () => ({
    meta: [
      { title: "لوحة التحكم الرئيسية | OYO Business OS" },
      { name: "description", content: "نظرة عامة على أداء الأعمال اليوم: المبيعات، المصروفات، الربح والمخزون." },
      { property: "og:title", content: "لوحة التحكم الرئيسية | OYO Business OS" },
      { property: "og:description", content: "نظرة عامة على أداء الأعمال اليوم: المبيعات، المصروفات، الربح والمخزون." },
    ],
  }),
  component: Dashboard,
});

function Kpi(props: { icon: LucideIcon; label: string; value: number; change: number; versus: string }) {
  const up = props.change >= 0;
  const Arrow = up ? ArrowUp : ArrowDown;
  return (
    <Panel className="min-w-0 p-3">
      <div className="flex items-center gap-2">
        <props.icon className="size-6 shrink-0 text-primary" strokeWidth={1.8} />
        <span className="truncate text-sm font-semibold">{props.label}</span>
      </div>
      <Money value={props.value} className="mt-1.5 block text-xl" />
      <div className="mt-1 flex items-center justify-between gap-1 text-[11px]">
        <span className="truncate text-muted-foreground">{props.versus}</span>
        <span className={cn("flex shrink-0 items-center font-bold", up ? "text-success" : "text-destructive")} dir="ltr">
          <Arrow className="size-3" />
          {up ? "+" : ""}
          {props.change}%
        </span>
      </div>
    </Panel>
  );
}

const CHART = { w: 320, h: 150, left: 30, right: 8, top: 10, bottom: 22 };

function SalesChart() {
  const peak = Math.max(...WEEK_SALES.map((d) => d.total));
  const top = Math.max(5000, Math.ceil(peak / 5000) * 5000);
  const ticks = [0, 1, 2, 3, 4].map((i) => (top / 4) * i);
  const plotW = CHART.w - CHART.left - CHART.right;
  const plotH = CHART.h - CHART.top - CHART.bottom;
  const x = (i: number) => CHART.left + (plotW * i) / (WEEK_SALES.length - 1);
  const y = (v: number) => CHART.top + plotH * (1 - v / top);
  const line = WEEK_SALES.map((d, i) => `${i === 0 ? "M" : "L"}${x(i)} ${y(d.total)}`).join(" ");
  const base = CHART.top + plotH;
  return (
    <svg
      viewBox={`0 0 ${CHART.w} ${CHART.h}`}
      className="mt-2 w-full text-primary"
      style={{ direction: "ltr" }}
      role="img"
      aria-label="رسم خطي لمبيعات آخر سبعة أيام"
    >
      {ticks.map((t) => (
        <g key={t}>
          <line x1={CHART.left} x2={CHART.w - CHART.right} y1={y(t)} y2={y(t)} className="stroke-border" strokeWidth="1" />
          <text x={CHART.left - 5} y={y(t) + 3} textAnchor="end" className="fill-muted-foreground text-[9px]">
            {t === 0 ? "0" : `${t / 1000}K`}
          </text>
        </g>
      ))}
      <path d={`${line} L${x(WEEK_SALES.length - 1)} ${base} L${x(0)} ${base} Z`} fill="currentColor" opacity="0.15" />
      <path d={line} fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
      {WEEK_SALES.map((d, i) => (
        <g key={d.day}>
          <circle cx={x(i)} cy={y(d.total)} r="3" fill="currentColor" />
          <text x={x(i)} y={CHART.h - 6} textAnchor="middle" className="fill-muted-foreground text-[9px]">
            {Number(d.day.slice(8))}/{Number(d.day.slice(5, 7))}
          </text>
        </g>
      ))}
    </svg>
  );
}

function Donut({ percent }: { percent: number }) {
  const r = 26;
  const c = 2 * Math.PI * r;
  return (
    <div className="relative size-20 shrink-0">
      <svg viewBox="0 0 64 64" className="size-full -rotate-90" aria-hidden="true">
        <circle cx="32" cy="32" r={r} fill="none" className="stroke-primary-soft" strokeWidth="7" />
        <circle
          cx="32" cy="32" r={r} fill="none" className="stroke-primary" strokeWidth="7" strokeLinecap="round"
          strokeDasharray={`${(c * percent) / 100} ${c}`}
        />
      </svg>
      <span className="absolute inset-0 flex items-center justify-center text-lg font-bold" dir="ltr">
        {percent}%
      </span>
    </div>
  );
}

type Shortcut = { icon: LucideIcon; label: string; to?: "/pos" };

const SHORTCUTS: Shortcut[] = [
  { icon: Calculator, label: "نقطة البيع (POS)", to: "/pos" },
  { icon: Package, label: "المنتجات والأصناف" },
  { icon: UsersRound, label: "العملاء والديون" },
  { icon: Truck, label: "الموردون والمشتريات" },
  { icon: ChartNoAxesColumn, label: "التقارير والتحليلات" },
  { icon: Boxes, label: "المخزون والجرد" },
  { icon: Landmark, label: "المحاسبة والمالية" },
  { icon: Settings, label: "الإعدادات والصلاحيات" },
];

function Dashboard() {
  const navigate = useNavigate();
  const branchId = useAppState((s) => s.branchId);
  const readIds = useAppState((s) => s.readNotices);
  const [branchOpen, setBranchOpen] = useState(false);
  const branch = BRANCHES.find((b) => b.id === branchId) ?? BRANCHES[0];
  const unread = noticeCounts(applyRead(NOTICES, readIds)).unread;

  const totals = WEEK_SALES.map((d) => d.total);
  const today = totals[totals.length - 1] ?? 0;
  const yesterday = totals[totals.length - 2] ?? 0;
  const stockPercent = percentOf(STOCK_SUMMARY.availableCount, STOCK_SUMMARY.itemCount);

  return (
    <Screen
      activeTab="home"
      header={
        <header className="bg-gradient-primary px-4 pt-3 text-primary-foreground">
          <div className="text-center text-sm font-semibold" dir="ltr">
            OYO Business OS
          </div>
          <div className="mt-2 flex items-center justify-between gap-2">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-primary-foreground text-primary">
              <UserRound className="size-6" />
            </span>
            <button
              type="button"
              onClick={() => setBranchOpen(true)}
              className="flex min-w-0 items-center gap-2 rounded-xl border border-primary-foreground/40 bg-primary-foreground/10 px-3 py-2 text-sm font-semibold"
            >
              <Store className="size-5 shrink-0" />
              <span className="truncate">{branch?.name}</span>
              <ChevronDown className="size-4 shrink-0" />
            </button>
            <Link to="/notifications" aria-label="الإشعارات" className="relative flex size-10 shrink-0 items-center justify-center">
              <Bell className="size-6" />
              {unread > 0 ? (
                <span className="absolute -end-0.5 top-0 flex size-5 items-center justify-center rounded-full bg-destructive text-[11px] font-bold" dir="ltr">
                  {unread}
                </span>
              ) : null}
            </Link>
          </div>
          <div className="-mx-4 mt-3 h-4 rounded-t-3xl bg-background" />
        </header>
      }
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 className="flex items-center gap-2 text-xl font-bold">
            <LayoutGrid className="size-6 shrink-0 text-primary" />
            لوحة التحكم الرئيسية
          </h1>
          <p className="mt-1 font-semibold">مرحباً بك، {DEMO_USER}</p>
          <p className="text-sm text-muted-foreground">نظرة عامة على أداء الأعمال اليوم</p>
        </div>
        <span className="flex shrink-0 items-center gap-1.5 rounded-xl border border-border bg-card px-2.5 py-2 text-xs font-semibold">
          <Calendar className="size-4 text-primary" />
          اليوم: <span dir="ltr">{DEMO_TODAY}</span>
        </span>
      </div>

      <div className="mt-3 grid grid-cols-2 gap-3">
        <Kpi icon={Calculator} label="المبيعات اليوم" value={DASHBOARD.salesToday} change={percentChange(today, yesterday)} versus="مقارنة بالأمس" />
        <Kpi icon={ShoppingCart} label="مبيعات آخر 7 أيام" value={sum(totals)} change={FINANCE_TODAY.weekSalesChange} versus="عن الأسبوع الماضي" />
        <Kpi icon={Wallet} label="إجمالي المصروفات" value={FINANCE_TODAY.expenses} change={FINANCE_TODAY.expensesChange} versus="مقارنة بالأمس" />
        <Kpi icon={Coins} label="صافي الربح" value={FINANCE_TODAY.netProfit} change={FINANCE_TODAY.netProfitChange} versus="مقارنة بالأمس" />
      </div>

      <Panel className="mt-3 p-3">
        <h2 className="flex items-center gap-2 font-bold">
          <ChartNoAxesColumn className="size-5 text-primary" />
          حركة المبيعات <span className="text-sm font-medium text-muted-foreground">(آخر 7 أيام)</span>
        </h2>
        <SalesChart />
      </Panel>

      <Panel className="mt-3 flex items-center gap-3 p-3">
        <div className="min-w-0 flex-1">
          <div className="text-sm font-semibold">مستوى المخزون</div>
          <div className="mt-1 flex items-center gap-1.5 font-bold text-success">
            <CircleCheck className="size-5" />
            متوفر
          </div>
          <div className="text-xs text-muted-foreground">من إجمالي الأصناف</div>
        </div>
        <Donut percent={stockPercent} />
        <div className="min-w-0 flex-1 border-s border-border ps-3">
          <div className="flex items-center gap-1.5 text-sm font-semibold">
            <Package className="size-5 text-primary" />
            المخزون الحالي
          </div>
          <Money value={STOCK_SUMMARY.value} className="mt-1 block text-lg" />
          <span className="mt-1 inline-block rounded-full bg-primary-soft px-2.5 py-0.5 text-xs font-semibold text-primary-deep">
            <span dir="ltr">{STOCK_SUMMARY.itemCount}</span> صنف
          </span>
        </div>
      </Panel>

      <SectionTitle
        action={
          <Link to="/sections" className="text-sm font-semibold text-primary">
            كل الأقسام
          </Link>
        }
      >
        <span className="flex items-center gap-2">
          <Zap className="size-5 text-primary" />
          الاختصارات السريعة
        </span>
      </SectionTitle>
      <div className="grid grid-cols-4 gap-2">
        {SHORTCUTS.map((s) => (
          <button
            key={s.label}
            type="button"
            onClick={() => (s.to ? void navigate({ to: s.to }) : comingSoon(s.label))}
            className={cn(
              "flex min-w-0 flex-col items-center gap-1.5 rounded-2xl px-1 py-3 text-center shadow-card active:scale-[0.98]",
              s.to ? "bg-gradient-primary text-primary-foreground" : "bg-card",
            )}
          >
            <s.icon className={cn("size-7", s.to ? "" : "text-primary")} strokeWidth={1.6} />
            <span className="text-xs font-bold leading-tight">{s.label}</span>
          </button>
        ))}
      </div>
      <p className="mt-3 text-center text-xs text-muted-foreground">الأرقام المعروضة بيانات تجريبية</p>

      <BottomSheet open={branchOpen} onOpenChange={setBranchOpen} title="اختر الفرع">
        <SheetOptions
          options={BRANCHES.map((b) => ({ value: b.id, label: b.name }))}
          value={branchId}
          onSelect={(id) => {
            setBranch(id);
            setBranchOpen(false);
          }}
        />
      </BottomSheet>
    </Screen>
  );
}
