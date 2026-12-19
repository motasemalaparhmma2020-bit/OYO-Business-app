import { Link } from "@tanstack/react-router";
import { Boxes, ChartNoAxesColumn, Ellipsis, House, Plus, ShoppingCart } from "lucide-react";
import type { ReactNode } from "react";

import { cn } from "@/lib/utils";

import { comingSoon } from "./comingSoon";

export type NavTab = "home" | "sales" | "inventory" | "reports" | "more";

const itemClass = (active: boolean) =>
  cn(
    "flex flex-1 flex-col items-center gap-0.5 py-2 text-xs",
    active ? "font-bold text-primary" : "text-muted-foreground",
  );

function Item(props: { icon: ReactNode; label: string }) {
  return (
    <>
      {props.icon}
      <span>{props.label}</span>
    </>
  );
}

/** The unified bottom navigation used by every screen. */
export function BottomNav({ active }: { active: NavTab }) {
  return (
    <nav className="relative flex items-end rounded-t-3xl bg-card px-2 pb-1 shadow-card">
      <Link to="/" className={itemClass(active === "home")}>
        <Item icon={<House className="size-6" />} label="الرئيسية" />
      </Link>
      <Link to="/pos" className={itemClass(active === "sales")}>
        <Item icon={<ShoppingCart className="size-6" />} label="المبيعات" />
      </Link>
      <div className="flex flex-1 justify-center">
        <Link
          to="/quick"
          aria-label="العمليات السريعة"
          className="-mt-6 mb-2 flex size-14 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-fab active:scale-95"
        >
          <Plus className="size-7" strokeWidth={2.5} />
        </Link>
      </div>
      <Link to="/inventory" className={itemClass(active === "inventory")}>
        <Item icon={<Boxes className="size-6" />} label="المخزون" />
      </Link>
      <button type="button" className={itemClass(active === "reports")} onClick={() => comingSoon("التقارير")}>
        <Item icon={<ChartNoAxesColumn className="size-6" />} label="التقارير" />
      </button>
      <Link to="/services" className={itemClass(active === "more")}>
        <Item icon={<Ellipsis className="size-6" />} label="المزيد" />
      </Link>
    </nav>
  );
}
