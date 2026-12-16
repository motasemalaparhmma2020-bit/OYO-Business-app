package com.oyoplast.myoyobusinessapp.data

import kotlin.math.ln
import kotlin.math.sqrt

/** Offline Arabic intent model. Character trigram TF-IDF prototypes support inflected words.
 * Unknown questions fall back to literal lookup; no financial facts enter training.
 */
internal object LocalIntent {
    private val examples = mapOf(
        "income" to "راتبي الشهري|كم كسبت هذا الشهر|كم دخلت فلوس|كم صرفنا|وين راحت فلوسي|ميزانيتي الشهرية|كم صرفت من راتبي|كم انفقت هذا الشهر|ايش المتبقي من الدخل|مصروفاتي الشهرية",
        "wallet" to "كم معي فلوس|كم باقي في المحفظة|رصيد المحافظ|رصيدي كم|كم معانا سيولة|كم معانا نقدية|كم معي بالصندوق|فلوس الكاش",
        "goal" to "كم وفرت|كم جمعت للهدف|مدخراتي|كيف تقدمي نحو اهداف الادخار|ايش اهدافنا|الفلوس المدخرة",
        "debt" to "كم علي ديون|من يطالبني|كم لي عند الناس|ديون العملاء|من عليه فلوس|من له عندي|سلفي وديوني",
        "profit" to "كم ربحنا|كم كسب المحل|نتيجة النشاط|كم خسرنا|صافي ارباحنا|الدخل بعد التكاليف|كم مكسبنا|كم طلع لنا ربح",
        "sales" to "كم مبيعاتنا|بكم بعنا|كم كان البيع|ايش مبيعات المحل|اجمالي المبيعات|كم بعنا اليوم"
    )
    private fun features(text:String):Set<String> = text.lowercase().replace('أ','ا').replace('إ','ا').replace('آ','ا')
        .replace('ة','ه').replace('ى','ي').split(' ','؟','?','،').filter { it.length>=3 && it !in listOf("ايش","اليوم","هذا") }
        .flatMap { ("_"+it+"_").windowed(3) }.toSet()
    private val training = examples.flatMap { (label,rows) -> rows.split('|').map { label to features(it) } }
    private val weights = training.flatMap { it.second }.groupingBy { it }.eachCount().mapValues {
        val idf = 1.0 + ln((training.size+1.0)/(it.value+1.0))
        idf*idf
    }
    private fun norm(x:Set<String>) = sqrt(x.sumOf { weights[it] ?: 16.0 })
    fun predict(text:String):String? {
        if(text.any { it.isDigit() }) return null
        val query=features(text)
        if(query.isEmpty()) return null
        val length=norm(query)
        val scores=mutableMapOf<String,Double>()
        for((intent,row) in training){
            val dot=row.filter { it in query }.sumOf { weights.getValue(it) }
            val score=dot/(length*norm(row))
            scores[intent]=maxOf(score,scores[intent] ?: 0.0)
        }
        val best=scores.entries.sortedByDescending { it.value }
        return best.first().takeIf { it.value>=0.53 && it.value-best[1].value>0.10 }?.key
    }
}
