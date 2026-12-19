import { createFileRoute, useNavigate } from "@tanstack/react-router";
import { GripVertical, Info, Smartphone } from "lucide-react";
import { useRef, useState } from "react";
import { toast } from "sonner";

import { BigButton, PageHeader, Panel, Screen, SectionTitle, SERVICE_ICONS, ServiceTile } from "@/components/oyo";
import { Switch } from "@/components/ui/switch";
import {
  CUSTOMIZABLE_SERVICES, DEFAULT_HOME_SERVICES, MAX_HOME_SERVICES, moveHomeService, SERVICES,
  toggleHomeService, type ServiceId,
} from "@/domain/services";
import { saveHomeServices } from "@/state/actions";
import { getState } from "@/state/store";

export const Route = createFileRoute("/customize")({
  head: () => ({
    meta: [
      { title: "تخصيص الخدمات الرئيسية | OYO Business OS" },
      { name: "description", content: "اختر حتى 6 خدمات تظهر في الصفحة الرئيسية ورتّبها." },
      { property: "og:title", content: "تخصيص الخدمات الرئيسية | OYO Business OS" },
      { property: "og:description", content: "اختر حتى 6 خدمات تظهر في الصفحة الرئيسية ورتّبها." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Customize,
});

const ROW_HEIGHT = 60;

function Customize() {
  const navigate = useNavigate();
  const [active, setActive] = useState<ServiceId[]>(() => getState().homeServices);
  const drag = useRef<{ index: number; startY: number } | null>(null);
  const extras = CUSTOMIZABLE_SERVICES.filter((id) => !active.includes(id));

  const toggle = (id: ServiceId) => {
    const result = toggleHomeService(active, id);
    if (result.refused) toast.error(`الحد الأقصى ${MAX_HOME_SERVICES} خدمات، أوقف خدمة أولًا`);
    else setActive(result.active);
  };

  const row = (id: ServiceId, index: number | null) => {
    const Icon = SERVICE_ICONS[id];
    return (
      <div key={id} className="flex items-center gap-3 px-4" style={{ height: ROW_HEIGHT }}>
        <Icon className="size-7 shrink-0 text-primary-deep" strokeWidth={1.6} />
        <div className="min-w-0 flex-1">
          <div className="truncate font-bold">{SERVICES[id].label}</div>
          <div className="truncate text-xs text-muted-foreground">{SERVICES[id].description}</div>
        </div>
        <Switch
          dir="ltr"
          checked={index !== null}
          onCheckedChange={() => toggle(id)}
          aria-label={SERVICES[id].label}
          className="h-6 w-11 [&>span]:size-5 [&>span]:data-[state=checked]:translate-x-5"
        />
        <button
          type="button"
          aria-label="اسحب لإعادة الترتيب"
          disabled={index === null}
          className="touch-none p-1 text-muted-foreground disabled:opacity-30"
          onPointerDown={(e) => {
            if (index === null) return;
            e.currentTarget.setPointerCapture(e.pointerId);
            drag.current = { index, startY: e.clientY };
          }}
          onPointerMove={(e) => {
            const d = drag.current;
            if (!d) return;
            const steps = Math.round((e.clientY - d.startY) / ROW_HEIGHT);
            if (steps === 0) return;
            const target = Math.max(0, Math.min(active.length - 1, d.index + steps));
            if (target === d.index) return;
            setActive((list) => moveHomeService(list, d.index, target));
            drag.current = { index: target, startY: d.startY + (target - d.index) * ROW_HEIGHT };
          }}
          onPointerUp={() => (drag.current = null)}
          onPointerCancel={() => (drag.current = null)}
        >
          <GripVertical className="size-5" />
        </button>
      </div>
    );
  };

  return (
    <Screen
      activeTab="home"
      footerMode="flow"
      header={<PageHeader back title="تخصيص الخدمات الرئيسية" subtitle={`اختر حتى ${MAX_HOME_SERVICES} خدمات تظهر في الرئيسية`} />}
      footer={
        <>
          <BigButton
            onClick={() => {
              saveHomeServices(active);
              toast.success("تم حفظ التخصيص على هذا الجهاز");
              void navigate({ to: "/" });
            }}
          >
            حفظ التخصيص
          </BigButton>
          <button
            type="button"
            className="w-full py-1 text-center font-semibold text-primary"
            onClick={() => setActive(DEFAULT_HOME_SERVICES)}
          >
            استعادة الافتراضي
          </button>
        </>
      }
    >
      <div className="rounded-3xl border border-primary-soft bg-primary-soft/50 p-3">
        <div className="mb-2 flex items-center justify-between px-1">
          <h2 className="font-bold">معاينة الرئيسية</h2>
          <Smartphone className="size-5 text-primary" />
        </div>
        {active.length === 0 ? (
          <p className="py-4 text-center text-sm text-muted-foreground">لم تُفعّل أي خدمة</p>
        ) : (
          <div className="grid grid-cols-3 gap-2">
            {active.map((id) => (
              <ServiceTile key={id} compact icon={SERVICE_ICONS[id]} label={SERVICES[id].label} />
            ))}
          </div>
        )}
      </div>

      <SectionTitle
        action={
          <span className="flex items-center gap-1 rounded-full bg-primary-soft px-3 py-1 text-xs font-medium text-primary">
            <Info className="size-3.5" />
            رتّب الخدمات بالسحب
          </span>
        }
      >
        الخدمات المفعلة{" "}
        <span className="font-medium" dir="ltr">
          ({active.length}/{MAX_HOME_SERVICES})
        </span>
      </SectionTitle>
      <Panel className="divide-y divide-border">{active.map((id, i) => row(id, i))}</Panel>

      {extras.length > 0 ? (
        <>
          <SectionTitle>
            خدمات إضافية <span className="font-medium">({extras.length})</span>
          </SectionTitle>
          <Panel className="divide-y divide-border">{extras.map((id) => row(id, null))}</Panel>
        </>
      ) : null}
    </Screen>
  );
}
