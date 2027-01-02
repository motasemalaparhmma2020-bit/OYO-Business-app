import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { Calculator, Check, Plus, ScanBarcode, Search, ShoppingCart } from "lucide-react";
import { useState } from "react";

import { BigButton, BlueBody, BlueHeader, Chip, comingSoon, EmptyState, Money, Screen } from "@/components/oyo";
import { CATEGORIES, PRODUCTS, priceOf } from "@/data/demo";
import { cartTotals } from "@/domain/cart";
import type { CategoryId } from "@/domain/types";
import { addProduct } from "@/state/actions";
import { useAppState } from "@/state/store";

export const Route = createFileRoute("/pos")({
  head: () => ({
    meta: [
      { title: "نقطة البيع السريع | OYO Business OS" },
      { name: "description", content: "اختر الأصناف وأضفها إلى السلة وأتمم البيع بسرعة." },
      { property: "og:title", content: "نقطة البيع السريع | OYO Business OS" },
      { property: "og:description", content: "اختر الأصناف وأضفها إلى السلة وأتمم البيع بسرعة." },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Pos,
});

function Pos() {
  const navigate = useNavigate();
  const cart = useAppState((s) => s.cart);
  const totals = cartTotals(cart, priceOf);
  const [category, setCategory] = useState<CategoryId | "all">("all");
  const products = PRODUCTS.filter((p) => category === "all" || p.category === category);

  return (
    <Screen
      activeTab="sales"
      header={<BlueHeader title="نقطة البيع السريع (POS)" icon={<Calculator className="size-7" />} />}
      footer={
        <>
          <Link to="/cart" className="flex h-12 items-center justify-between rounded-2xl border border-border bg-card px-4 shadow-card">
            <span className="text-lg font-bold">الإجمالي</span>
            <span className="flex items-center gap-3">
              <Money value={totals.subtotal} className="text-xl" />
              <span className="relative">
                <ShoppingCart className="size-7" />
                {totals.lineCount > 0 ? (
                  <span className="absolute -end-2 -top-2 flex size-5 items-center justify-center rounded-full bg-destructive text-xs font-bold text-destructive-foreground">
                    {totals.lineCount}
                  </span>
                ) : null}
              </span>
            </span>
          </Link>
          <BigButton disabled={totals.lineCount === 0} onClick={() => void navigate({ to: "/cart" })}>
            <Check className="size-5" />
            إتمام البيع
          </BigButton>
        </>
      }
    >
      <BlueBody>
        <div className="flex gap-2">
          <Link to="/product-search" className="flex h-12 min-w-0 flex-1 items-center gap-2 rounded-2xl border border-border bg-card ps-1.5 pe-4 shadow-card">
            <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-primary text-primary-foreground">
              <Search className="size-5" />
            </span>
            <span className="truncate text-sm text-muted-foreground">ابحث عن صنف أو امسح الباركود</span>
          </Link>
          <button
            type="button"
            aria-label="مسح الباركود"
            onClick={() => comingSoon("مسح الباركود")}
            className="flex size-12 shrink-0 items-center justify-center rounded-2xl border border-border bg-card text-primary shadow-card"
          >
            <ScanBarcode className="size-6" />
          </button>
        </div>

        <div className="no-scrollbar -mx-4 mt-3 flex gap-2 overflow-x-auto px-4 py-1">
          <Chip active={category === "all"} onClick={() => setCategory("all")}>الكل</Chip>
          {CATEGORIES.map((c) => (
            <Chip key={c.id} active={category === c.id} onClick={() => setCategory(c.id)}>
              {c.label}
            </Chip>
          ))}
        </div>

        {products.length === 0 ? <EmptyState title="لا توجد أصناف في هذه الفئة" /> : null}
        <div className="mt-3 grid grid-cols-3 gap-2">
          {products.map((p) => (
            <button
              key={p.id}
              type="button"
              onClick={() => addProduct(p.id)}
              aria-label={`أضف ${p.name}`}
              className="flex min-w-0 flex-col rounded-2xl border border-border bg-card p-2 text-center shadow-card active:scale-[0.98]"
            >
              <img src={p.image} alt={p.name} width={400} height={400} className="mx-auto size-16 object-contain" />
              <div className="mt-1 truncate text-sm font-bold">{p.name}</div>
              <div className="truncate text-xs text-muted-foreground">{p.unit}</div>
              <div className="mt-1.5 flex items-center justify-between gap-1">
                <span className="flex size-6 shrink-0 items-center justify-center rounded-md bg-primary text-primary-foreground">
                  <Plus className="size-4" strokeWidth={3} />
                </span>
                <Money value={p.price} className="text-sm" />
              </div>
            </button>
          ))}
        </div>
      </BlueBody>
    </Screen>
  );
}
