import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { ArrowUp, ChevronDown, ChevronLeft, HardDrive, Store, TrendingUp, Users, Wallet } from "lucide-react";
import { useState } from "react";

import {
  BottomSheet, comingSoon, Money, PageHeader, Panel, Screen, SectionTitle, SERVICE_ICONS,
  ServiceTile, SheetOptions, SyncLegend, TXN_ICONS,
} from "@/components/oyo";
import { BRANCHES, DASHBOARD, DEMO_TODAY, STORE_NAME, TRANSACTIONS } from "@/data/demo";
import { dayLabel, formatTime } from "@/domain/dates";
import { formatAmount } from "@/domain/money";
import { SERVICES, type ServiceId } from "@/domain/services";
import { setBranch } from "@/state/actions";
import { useAppState } from "@/state/store";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "الرئيسية | OYO Business OS" },
      { name: "description", content: "لوحة المتجر: مبيعات اليوم، النقد المتاح، الخدمات وآخر العمليات." },
      { property: "og:title", content: "الرئيسية | OYO Business OS" },
      { property: "og:description", content: "لوحة المتجر: مبيعات اليوم، النقد المتاح، الخدمات وآخر العمليات." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Home,
});

function Home() {
  const navigate = useNavigate();
  const homeServices = useAppState((s) => s.homeServices);
  const branchId = useAppState((s) => s.branchId);
  const business = useAppState((s) => s.business);
  const [sheet, setSheet] = useState<"branch" | "sync" | null>(null);
  const branch = BRANCHES.find((b) => b.id === branchId) ?? BRANCHES[0];

  const openService = (id: ServiceId) => {
    if (id === "pos") void navigate({ to: "/pos" });
    else if (id === "inventory") void navigate({ to: "/inventory" });
    else if (id === "sales") void navigate({ to: "/sale-invoice" });
    else if (id === "purchases") void navigate({ to: "/purchase-invoice" });
    else comingSoon(SERVICES[id].label);
  };

  return (
    <Screen
      activeTab="home"
      header={
        <PageHeader
          title="صباح الخير"
          subtitle={
            <button
              type="button"
              onClick={() => setSheet("branch")}
              className="flex items-center gap-1 text-base font-medium text-foreground"
            >
              {business?.name ?? STORE_NAME}
              <ChevronDown className="size-4" />
            </button>
          }
        >
          <div className="mt-2 flex items-center gap-3">
            <button
              type="button"
              onClick={() => setSheet("sync")}
              className="flex items-center gap-1.5 rounded-full bg-muted px-3 py-1.5 text-sm font-semibold"
            >
              <HardDrive className="size-4" />
              حفظ محلي
            </button>
            <span className="text-xs text-muted-foreground">{branch?.name} · المزامنة غير مفعّلة بعد</span>
          </div>
        </PageHeader>
      }
    >
      <section className="bg-gradient-primary flex rounded-3xl p-4 text-primary-foreground shadow-fab">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2 text-sm opacity-90">
            <Store className="size-5" />
            مبيعات اليوم
          </div>
          <div className="mt-1 text-4xl font-bold" dir="rtl">
            <span dir="ltr">{formatAmount(DASHBOARD.salesToday)}</span>{" "}
            <span className="text-lg font-medium">ريال</span>
          </div>
          <div className="mt-3 flex gap-3 border-t border-primary-foreground/25 pt-3">
            <div className="flex-1">
              <div className="flex items-center gap-1.5 text-xs opacity-90">
                <Wallet className="size-4" />
                النقد المتاح
              </div>
              <Money value={DASHBOARD.cashAvailable} tone="inverse" className="text-lg" />
            </div>
            <div className="flex-1 border-s border-primary-foreground/25 ps-3">
              <div className="flex items-center gap-1.5 text-xs opacity-90">
                <Users className="size-4" />
                ذمم مدينة
              </div>
              <Money value={DASHBOARD.receivables} tone="inverse" className="text-lg" />
            </div>
          </div>
        </div>
        <div className="ms-3 flex w-24 shrink-0 flex-col items-center border-s border-primary-foreground/25 ps-3">
          <div className="text-xs opacity-90">مقارنة بالأمس</div>
          <div className="mt-1.5 flex items-center gap-1 rounded-full border border-primary-foreground/50 bg-primary-foreground/15 px-2.5 py-0.5 text-sm font-bold" dir="ltr">
            <ArrowUp className="size-3.5" />+{DASHBOARD.changeVsYesterday}%
          </div>
          <svg viewBox="0 0 100 50" className="mt-auto w-full" aria-hidden="true">
            <path d="M0 45 C15 40 22 30 35 34 S55 12 68 18 S88 8 100 4 V50 H0 Z" fill="currentColor" opacity="0.3" />
            <path d="M0 45 C15 40 22 30 35 34 S55 12 68 18 S88 8 100 4" fill="none" stroke="currentColor" strokeWidth="2" />
          </svg>
        </div>
      </section>

      <button type="button" onClick={() => void navigate({ to: "/dashboard" })} className="mt-3 block w-full text-start">
        <Panel className="flex items-center gap-3 p-4">
          <div className="min-w-0 flex-1">
            <div className="text-lg font-bold">أداء متجرك هذا الأسبوع</div>
            <div className="text-sm text-muted-foreground">
              المبيعات <span className="font-bold text-success" dir="ltr">↑ 12%</span> مقارنة بالأسبوع الماضي
            </div>
          </div>
          <div className="flex size-12 items-center justify-center rounded-2xl bg-primary-soft text-primary">
            <TrendingUp className="size-7" />
          </div>
          <ChevronLeft className="size-5 text-muted-foreground" />
        </Panel>
      </button>

      <SectionTitle
        action={
          <Link to="/customize" className="text-sm font-semibold text-primary">
            تخصيص
          </Link>
        }
      >
        خدماتي
      </SectionTitle>
      <div className="grid grid-cols-3 gap-3">
        {homeServices.map((id) => (
          <ServiceTile key={id} icon={SERVICE_ICONS[id]} label={SERVICES[id].label} onClick={() => openService(id)} />
        ))}
      </div>

      <SectionTitle
        action={
          <Link to="/transactions" className="flex items-center gap-1 text-sm font-semibold text-primary">
            عرض الكل
            <ChevronLeft className="size-4" />
          </Link>
        }
      >
        آخر العمليات
      </SectionTitle>
      <Panel className="divide-y divide-border px-4">
        {TRANSACTIONS.slice(0, 2).map((t) => {
          const Icon = TXN_ICONS[t.kind];
          return (
            <Link key={t.id} to="/transactions" className="flex items-center gap-3 py-3">
              <Icon className="size-7 shrink-0 text-primary-deep" strokeWidth={1.6} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-bold">{t.title}</div>
                <div className="text-xs text-muted-foreground">
                  {dayLabel(t.date, DEMO_TODAY)} · {formatTime(t.date)}
                </div>
              </div>
              <Money value={t.amount} signed tone={t.amount < 0 ? "out" : "in"} />
            </Link>
          );
        })}
      </Panel>
      <p className="mt-3 text-center text-xs text-muted-foreground">الأرقام المعروضة بيانات تجريبية</p>

      <BottomSheet open={sheet === "branch"} onOpenChange={(o) => setSheet(o ? "branch" : null)} title="اختر الفرع">
        <SheetOptions
          options={BRANCHES.map((b) => ({ value: b.id, label: b.name }))}
          value={branchId}
          onSelect={(id) => {
            setBranch(id);
            setSheet(null);
          }}
        />
      </BottomSheet>
      <BottomSheet open={sheet === "sync"} onOpenChange={(o) => setSheet(o ? "sync" : null)} title="حالات العمليات">
        <SyncLegend />
      </BottomSheet>
    </Screen>
  );
}
