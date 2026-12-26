package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.model.*
import com.oyoplast.myoyobusinessapp.engine.checkedAdd
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss

@Composable internal fun MultiCurrencyInvoiceScreen(repository:BusinessRepository,sale:Boolean,onBack:()->Unit,onCart:(Boolean)->Unit={}){
    val catalog=repository.currencyCatalog
    var step by remember{mutableStateOf(0)}
    var code by remember{mutableStateOf("YER")}
    var rateText by remember{mutableStateOf("1")}
    var query by remember{mutableStateOf("")}
    var product by remember{mutableStateOf<Product?>(null)}
    var qty by remember{mutableStateOf("1")}
    var price by remember{mutableStateOf("")}
    val items=remember{mutableStateListOf<InvoiceItem>()}
    var discountText by remember{mutableStateOf("0")}
    var paidText by remember{mutableStateOf("")}
    var payment by remember{mutableStateOf(0)}
    var partyId by remember{mutableStateOf<String?>(null)}
    var funds by remember{mutableStateOf(BusinessRepository.FundsAccount.CASH)}
    var message by remember{mutableStateOf("")}
    var savedId by remember{mutableStateOf<String?>(null)}
    var closeAsk by remember{mutableStateOf(false)}
    val rate=if(code=="YER")FX_RATE_SCALE else parseFxDecimal(rateText,4)?.takeIf{it in 1..10_000_000_000L}
    val subtotal=runCatching{items.fold(0L){a,b->checkedAdd(a,b.total)}}.getOrNull()
    val discount=if(sale)parseFxDecimal(discountText,2) else 0L
    // OYO-TAX-02: a YER invoice here posts through processSale/processPurchase, so it carries VAT;
    // show the posted total. Foreign-currency invoices post without VAT by design.
    val yerTotals=if(code=="YER"&&subtotal!=null&&discount!=null&&discount in 0L..subtotal)
        (if(sale)repository.previewSaleTotals(items.toList(),discount) else repository.previewPurchaseTotals(items.toList())) else null
    val yerTax=if(code=="YER")yerTotals?.tax?:0L else 0L
    val total=if(code=="YER")yerTotals?.total else if(subtotal!=null&&discount!=null&&discount in 0L..subtotal)subtotal-discount else null
    val paid=when(payment){0->total;1->0L;else->parseFxDecimal(paidText,2)}
    val parties=repository.contacts.filter{it.type==if(sale)Contact.ContactType.CUSTOMER else Contact.ContactType.SUPPLIER}
    val available=if(code=="YER")repository.fundsBalance(funds) else repository.currencyCash.balance(code).amount
    val baseTotal=runCatching{if(total==null||total<=0||rate==null)null else if(code=="YER")total else historicValue(total,code,rate,catalog)}.getOrNull()
    fun money(n:Long?)=n?.let{catalog.nativeMoney(code,it)}?:"—"
    fun suggested(p:Product):String {
        val v=if(sale)p.sellPrice else p.buyPrice
        val converted=if(code=="YER")v else runCatching{if(v<=0||rate==null)0L else roundedRatio(listOf(v,FX_RATE_SCALE),listOf(rate))}.getOrDefault(0L)
        return formatFx(converted,2)
    }
    SideEffect{onCart(items.isNotEmpty()&&step!=2)}
    Column(Modifier.fillMaxSize().background(OyoCss.background).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Heading(if(sale)"فاتورة مبيعات" else "فاتورة مشتريات")
            Spacer(Modifier.weight(1f))
            TextButton({if(step==1){step=0;message=""}else if(items.isNotEmpty()&&step!=2)closeAsk=true else {onCart(false);onBack()}}){Text("رجوع")}
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("invoice-body"),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(step==0){
                Panel(Modifier.fillMaxWidth()){
                    Text("عملة الفاتورة",fontWeight=FontWeight.Bold)
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("YER" to "يمني","SAR" to "سعودي","USD" to "دولار").forEach{(c,txt)->
                            FilterChip(c==code,{code=c;rateText=formatFx(catalog.rate(c)!!.scaled,4);product=null;price="";message=""},label={Text(txt)},enabled=items.isEmpty(),modifier=Modifier.weight(1f).testTag("invoice-"+c))
                        }
                    }
                    if(code!="YER")OutlinedTextField(rateText,{rateText=it.take(16)},Modifier.fillMaxWidth().testTag("invoice-rate"),label={Text("سعر الصرف (ريال يمني)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    if(items.isNotEmpty())Text("عملة واحدة لكل فاتورة.",color=OyoCss.mutedForeground,fontSize=12.sp)
                }
                Panel(Modifier.fillMaxWidth()){
                    Heading("إضافة صنف")
                    OutlinedTextField(query,{query=it.take(100)},Modifier.fillMaxWidth(),label={Text("بحث بالاسم أو الباركود")},singleLine=true)
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        repository.products.filter{it.name.contains(query,true)||it.barcode.contains(query)}.forEach{p->
                            OyoChip(p.name, product?.id==p.id) { product=p;price=suggested(p);qty="1" }
                        }
                    }
                    product?.let{if(sale)Text("المتاح: "+repository.warehouseQuantity(it.id,"MAIN"),color=OyoCss.mutedForeground,fontSize=12.sp)}
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        OutlinedTextField(qty,{qty=it.take(18)},Modifier.weight(1f).testTag("invoice-qty"),label={Text("الكمية")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                        OutlinedTextField(price,{price=it.take(18)},Modifier.weight(1f).testTag("invoice-price"),label={Text("سعر الوحدة")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    }
                    Button({
                        val p=product
                        val q=qty.toDoubleOrNull();val v=parseFxDecimal(price,2)
                        val sum=if(q!=null&&v!=null)invoiceNativeTotal(q,v)else null
                        if(p==null||q==null||v==null||sum==null||rate==null){message="راجع الصنف والكمية والسعر.";return@Button}
                        if(sale&&q>repository.warehouseQuantity(p.id,"MAIN")){message="الكمية تتجاوز المخزون.";return@Button}
                        val item=InvoiceItem(p.id,p.name,q,v,sum)
                        val index=items.indexOfFirst{it.productId==p.id}
                        if(index<0)items.add(item)else items[index]=item
                        product=null;price="";qty="1";message=""
                    },Modifier.fillMaxWidth().testTag("invoice-add"),enabled=product!=null){Text("إضافة / تحديث الصنف")}
                }
                Panel(Modifier.fillMaxWidth()){
                    Heading("الأصناف ("+items.size+")")
                    if(items.isEmpty())Text("أضف صنفًا للفاتورة.",color=OyoCss.mutedForeground)
                    items.forEach{l->
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Text(l.productName,fontWeight=FontWeight.Bold);Text("${l.quantity} × "+money(l.unitPrice),color=OyoCss.mutedForeground,fontSize=12.sp)}
                            Text(money(l.total),fontWeight=FontWeight.Bold,color=OyoCss.primary)
                            TextButton({items.remove(l)}){Text("حذف")}
                        }
                    }
                    if(sale)OutlinedTextField(discountText,{discountText=it.take(18)},Modifier.fillMaxWidth(),label={Text("الخصم")},singleLine=true)
                    if(yerTax>0L)InvoiceAmount("ضريبة القيمة المضافة",money(yerTax))
                    InvoiceAmount("الإجمالي",money(total))
                    if(code!="YER")InvoiceAmount("القيمة الدفترية",baseTotal?.let{catalog.nativeMoney("YER",it)}?:"—")
                }
            }else if(step==1){
                Panel(Modifier.fillMaxWidth()){
                    Heading(if(sale)"العميل" else "المورد")
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        if(sale)OyoChip("عميل نقدي", partyId==null) { partyId=null }
                        parties.forEach{p->OyoChip(p.name, partyId==p.id) { partyId=p.id }}
                    }
                    if(!sale&&parties.isEmpty())Text("أضف موردًا من العملاء والموردين.",color=OyoCss.mutedForeground)
                    Heading("طريقة الدفع")
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("نقدي","آجل","جزئي").forEachIndexed{i,label->Box(Modifier.weight(1f)){OyoChip(label,payment==i){payment=i}}}
                    }
                    if(payment==2)OutlinedTextField(paidText,{paidText=it.take(18)},Modifier.fillMaxWidth().testTag("invoice-paid"),label={Text("المدفوع")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    if(payment!=1){
                        Text(if(sale)"حساب الاستلام" else "حساب الدفع",fontWeight=FontWeight.Bold)
                        if(code=="YER")Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            BusinessRepository.FundsAccount.entries.forEach{a->OyoChip(a.title, funds==a) { funds=a }}
                        }else Text("نقدية "+catalog.currencies.first{it.code==code}.name,color=OyoCss.primary)
                        Text("رصيد الحساب: "+money(available),color=OyoCss.mutedForeground)
                    }
                }
                Panel(Modifier.fillMaxWidth()){
                    Heading("ملخص الفاتورة")
                    InvoiceAmount("الإجمالي",money(total));if(yerTax>0L)InvoiceAmount("منها ضريبة",money(yerTax));InvoiceAmount("المدفوع",money(paid))
                    InvoiceAmount("المتبقي",if(total!=null&&paid!=null&&paid in 0..total)money(total-paid)else "—")
                    if(code!="YER"){InvoiceAmount("سعر الصرف",rateText+" ر.ي");InvoiceAmount("القيمة الدفترية",baseTotal?.let{catalog.nativeMoney("YER",it)}?:"—")}
                }
            }else{
                val doc=repository.invoices.find{it.id==savedId}
                val native=doc?.let{repository.invoiceCurrency(it.id)}
                if(doc!=null){
                    Surface(color=OyoCss.primarySoft,modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text("تم حفظ الفاتورة",color=OyoCss.primary,fontWeight=FontWeight.Bold,fontSize=20.sp)
                            Text(doc.id+" • "+(doc.contactName?:"عميل نقدي"))
                            InvoiceAmount("الإجمالي",money(native?.total?:doc.totalAmount))
                            InvoiceAmount("المدفوع",money(native?.paid?:doc.paidAmount))
                            InvoiceAmount("المتبقي",money(native?.due?:doc.totalAmount-doc.paidAmount))
                            if(native!=null)InvoiceAmount("سعر الصرف",formatFx(native.rate,4)+" ر.ي")
                            Text("تم تحديث المخزون والأرصدة والقيود المحاسبية.")
                        }
                    }
                    Panel(Modifier.fillMaxWidth()){
                        Heading("الأصناف")
                        doc.items.forEach{l->Text(l.productName+" • الكمية "+l.quantity)}
                    }
                }
            }
        }
        if(message.isNotBlank())Text(message,color=OyoCss.destructive,fontSize=13.sp)
        when(step){
            0->Button({step=1;message=""},Modifier.fillMaxWidth().testTag("invoice-next"),enabled=items.isNotEmpty()&&total!=null&&total>0&&rate!=null&&baseTotal!=null){Text("متابعة الدفع")}
            1->Button({
                val n=total;val p=paid;val r=rate;val d=discount
                if(n==null||p==null||r==null||d==null||p !in 0..n||n<=0||(payment==2&&(p==0L||p==n))||((!sale||p<n)&&partyId==null)||(!sale&&p>available)){
                    message="تحقق من العميل أو المورد والمبلغ ورصيد الدفع.";return@Button
                }
                if(repository.processCurrencyInvoice(sale,partyId,items.toList(),p,d,code,r,funds)){
                    savedId=repository.invoices.last().id;step=2;message=""
                }else message="تعذر الحفظ. لم تتغير الأرصدة أو المخزون."
            },Modifier.fillMaxWidth().testTag("invoice-save"),enabled=repository.hasDurableStore&&repository.canPerform(if(sale)BusinessAction.SALE else BusinessAction.PURCHASE)){Text("حفظ وترحيل الفاتورة")}
            else->Button({onCart(false);onBack()},Modifier.fillMaxWidth()){Text("تم")}
        }
    }
    if(closeAsk)AlertDialog(onDismissRequest={closeAsk=false},title={Text("إلغاء مسودة الفاتورة؟")},text={Text("لن يتم ترحيل الأصناف أو المبالغ.")},
        confirmButton={TextButton({onCart(false);onBack()}){Text("إلغاء المسودة")}},dismissButton={TextButton({closeAsk=false}){Text("متابعة")}})
}

@Composable private fun InvoiceAmount(label:String,value:String){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Text(value,color=OyoCss.primary,fontWeight=FontWeight.Bold)}
}

@Composable internal fun NativeDebtVoucherEditor(repository:BusinessRepository,invoiceId:String,onClose:()->Unit){
    val debt=repository.invoiceDebt(invoiceId)?:return
    val receipt=debt.invoice.type==Invoice.InvoiceType.SALE
    val code=debt.terms.code;val catalog=repository.currencyCatalog
    var amountText by remember{mutableStateOf("")}
    var rateText by remember{mutableStateOf(formatFx(catalog.rate(code)!!.scaled,4))}
    var note by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    val amount=parseFxDecimal(amountText,2)
    val rate=parseFxDecimal(rateText,4)
    val release=amount?.let{debt.release(it)}
    AlertDialog(onDismissRequest=onClose,title={Text(if(receipt)"سند قبض للفاتورة" else "سند صرف للفاتورة")},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(invoiceId+" • "+debt.invoice.contactName)
            Text("الدين المتبقي: "+catalog.nativeMoney(code,debt.native),fontWeight=FontWeight.Bold,color=OyoCss.primary)
            Text("القيمة الدفترية: "+catalog.nativeMoney("YER",debt.carrying),color=OyoCss.mutedForeground)
            Text("رصيد الحساب: "+catalog.nativeMoney(code,repository.currencyCash.balance(code).amount))
            OutlinedTextField(amountText,{amountText=it.take(18)},label={Text("المبلغ بعملة الفاتورة")},singleLine=true)
            OutlinedTextField(rateText,{rateText=it.take(16)},label={Text("سعر صرف السداد")},singleLine=true)
            if(release!=null)Text("تخفيض القيمة الدفترية للدين: "+catalog.nativeMoney("YER",release),color=OyoCss.primary)
            OutlinedTextField(note,{note=it.take(240)},label={Text("البيان")})
            if(message.isNotBlank())Text(message,color=OyoCss.destructive)
        }
    },confirmButton={TextButton({
        if(amount!=null&&rate!=null&&repository.settleNativeInvoice(repository.currencyCash.nextId(),invoiceId,amount,rate,note))onClose()
        else message="تأكد من المبلغ ورصيد الحساب والصلاحية."
    },enabled=release!=null&&rate!=null&&rate in 1..10_000_000_000L&&repository.canPerform(if(receipt)BusinessAction.RECEIPT else BusinessAction.PAYMENT)){Text("حفظ السند")}},dismissButton={TextButton(onClose){Text("إلغاء")}})
}
