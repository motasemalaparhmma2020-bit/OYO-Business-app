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
- **Profit margin at your plan** (100 a day): **82%** of every sale, after every cost.

## Year 1, month by month

| month | مشترك-شهر (subscriber-month)s a day | revenue | profit | cumulative (after $175 startup) |
| ---: | ---: | ---: | ---: | ---: |
| 1 | 5 | $10 | $2 | -$172 |
| 2 | 10 | $20 | $11 | -$162 |
| 3 | 18 | $36 | $25 | -$137 |
| 4 | 28 | $56 | $42 | -$95 |
| 5 | 40 | $80 | $62 | -$33 |
| 6 | 52 | $104 | $82 | $49 |
| 7 | 62 | $124 | $99 | $148 |
| 8 | 71 | $142 | $115 | $263 |
| 9 | 79 | $158 | $128 | $392 |
| 10 | 86 | $172 | $140 | $532 |
| 11 | 92 | $184 | $150 | $682 |
| 12 | 100 | $200 | $164 | $846 |

- **Year 1 operating profit: $1,021** on $1,286 of revenue.
- After the $175 startup spend: $846.
- Startup money earned back: month 6.
- Cash you need before it pays for itself: **$175**.

## What if

| scenario | margin at plan | break-even a day | year 1 profit |
| --- | ---: | ---: | ---: |
| Base plan | 82% | 4 | $1,021 |
| Price -10% | 80% | 4 | $892 |
| Volume -20% | 81% | 4 | $802 |
| Unit costs +15% | 80% | 4 | $992 |

No red flags in these numbers. They are only as good as the inputs: check every cost against a real quote.
