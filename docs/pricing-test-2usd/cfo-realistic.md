# Unit economics: OYO Business — اشتراك 2$ شهريًا

Every number below comes from the input file. Nothing is looked up or guessed.

## One مشترك-شهر (subscriber-month)

| line | per مشترك-شهر (subscriber-month) |
| --- | ---: |
| Price | $2.00 |
| عمولة Google Play 15% على الاشتراكات | -$0.30 |
| **Contribution** (what each مشترك-شهر (subscriber-month) leaves to pay the fixed costs) | **$1.70** (85%) |

## The margin that matters

Fixed costs: $6 a month (Cloudflare Workers + دومين $6).

- **Break-even: 4 مشترك-شهر (subscriber-month)s a day.** Below that you lose money every month.
- **Profit margin at your plan** (20 a day): **70%** of every sale, after every cost.

## Year 1, month by month

| month | مشترك-شهر (subscriber-month)s a day | revenue | profit | cumulative (after $175 startup) |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 1 | $2 | -$4 | -$179 |
| 2 | 2 | $4 | -$3 | -$182 |
| 3 | 4 | $8 | $1 | -$181 |
| 4 | 6 | $12 | $4 | -$177 |
| 5 | 8 | $16 | $8 | -$169 |
| 6 | 10 | $20 | $11 | -$158 |
| 7 | 12 | $24 | $14 | -$144 |
| 8 | 14 | $28 | $18 | -$126 |
| 9 | 16 | $32 | $21 | -$105 |
| 10 | 17 | $34 | $23 | -$82 |
| 11 | 18 | $36 | $25 | -$57 |
| 12 | 20 | $40 | $28 | -$29 |

- **Year 1 operating profit: $146** on $256 of revenue.
- After the $175 startup spend: -$29.
- Startup money earned back: not within year 1.
- Cash you need before it pays for itself: **$182**.

## What if

| scenario | margin at plan | break-even a day | year 1 profit |
| --- | ---: | ---: | ---: |
| Base plan | 70% | 4 | $146 |
| Price -10% | 67% | 4 | $120 |
| Volume -20% | 66% | 4 | $102 |
| Unit costs +15% | 68% | 4 | $140 |

## Red flags

- The startup spend is not earned back within year 1.
