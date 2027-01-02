package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.*
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import kotlinx.coroutines.launch

internal data class VoucherAccount(val id:String,val code:String,val name:String,val balance:Long)

@Composable internal fun VoucherEditor(party:String,receipt:Boolean,base:String,debtBalance:Long,catalog:CurrencyCatalog,
    accounts:List<VoucherAccount>,enabled:Boolean,onClose:()->Unit,baseScale:Long=100L,
    post:suspend (VoucherAccount,Long,Long,String)->String?) {
    var code by remember{mutableStateOf(base)}
    val available=accounts.filter{it.code==code}
    var accountId by remember(code){mutableStateOf(available.firstOrNull()?.id.orEmpty())}
    val account=available.firstOrNull{it.id==accountId}
    var amountText by remember{mutableStateOf("")}
    var rateText by remember(code){mutableStateOf(formatFx(catalog.rate(code)?.scaled?:0,4))}
    var note by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var saved by remember{mutableStateOf<String?>(null)}
    var savedAmount by remember{mutableStateOf(0L)}
    var savedEquivalent by remember{mutableStateOf(0L)}
    var savedRate by remember{mutableStateOf(0L)}
    val scope=rememberCoroutineScope()
    fun money(code:String,n:Long)=if(code==base&&baseScale==1L)formatFx(n,0)+" "+catalog.currencies.first{it.code==code}.symbol else catalog.nativeMoney(code,n)
    val amount=parseFxDecimal(amountText,if(code==base&&baseScale==1L)0 else 2)?.takeIf{it>0}
    val rate=if(code==base)catalog.rate(code)?.scaled else if(code=="YER")FX_RATE_SCALE else parseFxDecimal(rateText,4)?.takeIf{it in 1..10_000_000_000L}
    val equivalent=if(code==base)amount else runCatching {
        val minor=settlementValue(catalog,code,base,requireNotNull(amount),requireNotNull(rate),requireNotNull(catalog.rate(base)).scaled)
        val divisor=100L/baseScale
        require(minor%divisor==0L);minor/divisor
    }.getOrNull()
    val valid=amount!=null && rate!=null && account!=null && equivalent!=null && equivalent<=debtBalance &&
        (receipt || amount<=account.balance)
    val title=if(receipt)"سند قبض" else "سند صرف"
    AlertDialog(onDismissRequest={if(!busy)onClose()},containerColor=Color.White,titleContentColor=OyoCss.foreground,textContentColor=OyoCss.foreground,
        title={Text(title,fontWeight=FontWeight.Bold)},text={
            Column(Modifier.fillMaxWidth().heightIn(max=520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Text(party,fontWeight=FontWeight.Bold,color=OyoCss.foreground,fontSize=18.sp)
                Text("الدين المتبقي: "+money(base,debtBalance),color=OyoCss.primary,fontWeight=FontWeight.Bold)
                if(saved!=null){
                    Surface(color=OyoCss.primarySoft,shape=androidx.compose.foundation.shape.RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text("تم حفظ السند محليًا",color=OyoCss.primary,fontWeight=FontWeight.Bold)
                            Text("رقم السند: "+saved)
                            Text(money(code,savedAmount),fontSize=24.sp,fontWeight=FontWeight.Bold,color=OyoCss.primary)
                            Text("تسوية الدين: "+money(base,savedEquivalent))
                            if(code!=base)Text("سعر الصرف المسجل: "+formatFx(savedRate,4)+" ر.ي")
                            Text("الحساب: "+(account?.name?:code))
                            Text(note.ifBlank{"دون بيان"})
                        }
                    }
                    Text("لم يُرسل للطرف الآخر. هذه عملية محلية.",color=OyoCss.mutedForeground,fontSize=12.sp)
                }else{
                    Text("العملة",color=OyoCss.mutedForeground,fontSize=13.sp)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        listOf("YER" to "يمني","SAR" to "سعودي","USD" to "دولار").forEach{(c,label)->
                            FilterChip(code==c,{code=c;error=""},label={Text(label)},enabled=!busy,modifier=Modifier.weight(1f).testTag("voucher-code-"+c))
                        }
                    }
                    Text(if(receipt)"الإيداع في" else "الدفع من",color=OyoCss.mutedForeground,fontSize=13.sp)
                    available.forEach{a->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                            RadioButton(accountId==a.id,{accountId=a.id;error=""},enabled=!busy)
                            Column(Modifier.weight(1f)){Text(a.name);Text(money(code,a.balance),color=OyoCss.mutedForeground,fontSize=12.sp)}
                        }
                    }
                    OutlinedTextField(amountText,{amountText=it.take(18);error=""},Modifier.fillMaxWidth().testTag("voucher-amount"),
                        label={Text("المبلغ ("+catalog.currencies.first{it.code==code}.symbol+")")},singleLine=true,
                        enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    if(code!=base && code!="YER")OutlinedTextField(rateText,{rateText=it.take(16);error=""},Modifier.fillMaxWidth().testTag("voucher-rate"),
                        label={Text("سعر هذه العملية بالريال اليمني")},singleLine=true,enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
                    if(code!=base && code=="YER") Text("الريال اليمني: السعر المرجعي 1",color=OyoCss.mutedForeground,fontSize=12.sp)
                    if(equivalent!=null)Surface(color=OyoCss.primarySoft,modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(10.dp)){Text("المبلغ المخصوم من الدين",color=OyoCss.mutedForeground,fontSize=12.sp);Text(money(base,equivalent),color=OyoCss.primary,fontSize=19.sp,fontWeight=FontWeight.Bold)}
                    }
                    OutlinedTextField(note,{note=it.take(240)},Modifier.fillMaxWidth().testTag("voucher-note"),label={Text("البيان (اختياري)")},enabled=!busy)
                    if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error,fontSize=13.sp)
                    if(!enabled)Text("الحفظ غير متاح لهذا الحساب.",color=OyoCss.mutedForeground,fontSize=12.sp)
                }
            }
        },confirmButton={
            TextButton(onClick={
                if(saved!=null){onClose();return@TextButton}
                if(!valid){error=if(equivalent!=null && equivalent>debtBalance)"المبلغ يتجاوز الدين المتبقي." else if(!receipt && amount!=null && account!=null && amount>account.balance)"رصيد حساب الدفع غير كافٍ." else "تحقق من الحساب والمبلغ وسعر الصرف.";return@TextButton}
                scope.launch {
                    busy=true
                    try{
                        val id=post(account!!,amount!!,rate!!,note.trim())
                        if(id!=null){savedAmount=amount;savedEquivalent=equivalent!!;savedRate=rate;saved=id}
                        else error="تعذر حفظ السند. لم تُغيّر الأرصدة."
                    }finally{busy=false}
                }
            },enabled=!busy&&(enabled||saved!=null),modifier=Modifier.testTag("voucher-save")){Text(if(saved!=null)"تم" else if(busy)"جارٍ الحفظ" else "حفظ السند")}
        },dismissButton={if(saved==null)TextButton(onClose,enabled=!busy){Text("إلغاء")}})
}

@Composable internal fun PersonalVoucherEditor(repository:PersonalRepository,debt:PersonalDebt,onClose:()->Unit){
    val base=repository.currency.name
    val accounts=repository.wallets.map{VoucherAccount(it.id,base,it.name,repository.walletBalance(it.id))}+
        defaultCashCodes.filter{it!=base}.map{VoucherAccount(it,it,"نقدية "+repository.currencyCatalog.currencies.first{c->c.code==it}.name,repository.currencyCash.balance(it).amount)}
    VoucherEditor(debt.name,!debt.owed,base,repository.debtBalance(debt.id),repository.currencyCatalog,accounts,repository.durable&&!repository.saving,onClose,repository.unitScale){account,amount,rate,note->
        val id=if(account.code==base)repository.nextId() else repository.currencyCash.nextId()
        val ok=repository.perform{
            if(account.code==base)settleDebt(id,debt.id,amount,account.id,note)
            else settleCurrencyDebt(id,debt.id,account.code,amount,rate,note)
        }
        id.takeIf{ok}
    }
}
@Composable internal fun BusinessVoucherEditor(repository:BusinessRepository,party:com.oyoplast.myoyobusinessapp.model.Contact,onClose:()->Unit){
    val receipt=party.type==com.oyoplast.myoyobusinessapp.model.Contact.ContactType.CUSTOMER
    val current=repository.contacts.firstOrNull{it.id==party.id}?:party
    val accounts=BusinessRepository.FundsAccount.entries.map{VoucherAccount(it.name,"YER",it.title,repository.fundsBalance(it))}+
        defaultCashCodes.filter{it!="YER"}.map{VoucherAccount(it,it,"نقدية "+repository.currencyCatalog.currencies.first{c->c.code==it}.name,repository.currencyCash.balance(it).amount)}
    VoucherEditor(party.name,receipt,"YER",repository.baseContactBalance(current.id),repository.currencyCatalog,accounts,
        repository.hasDurableStore&&repository.canPerform(if(receipt)BusinessAction.RECEIPT else BusinessAction.PAYMENT),onClose){account,amount,rate,note->
        val id=if(account.code=="YER")(10000+repository.vouchers.size).toString() else repository.currencyCash.nextId()
        val ok=if(account.code=="YER")repository.addVoucher(com.oyoplast.myoyobusinessapp.model.Voucher(id,
            if(receipt)com.oyoplast.myoyobusinessapp.model.Voucher.VoucherType.RECEIPT else com.oyoplast.myoyobusinessapp.model.Voucher.VoucherType.PAYMENT,
            party.id,party.name,amount,0L,note),BusinessRepository.FundsAccount.valueOf(account.id))
        else repository.postCurrencyVoucher(id,party.id,receipt,account.code,amount,rate,note)
        id.takeIf{ok}
    }
}

@Composable internal fun CurrencyVoucherLine(catalog:CurrencyCatalog,base:String,movement:CurrencyCashMovement){
    val v=movement.settlement?:return
    Column(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
        Text(movement.kind.title+" • "+catalog.nativeMoney(movement.code,movement.amount),fontWeight=FontWeight.Bold,color=OyoCss.primary)
        Text("سدد: "+catalog.nativeMoney(base,v.baseAmount)+" • سعر الصرف "+formatFx(movement.rate,4),fontSize=12.sp,color=OyoCss.mutedForeground)
        Text(movement.id+" • "+personalDate(movement.at),fontSize=12.sp,color=OyoCss.mutedForeground)
        if(movement.note.isNotBlank())Text(movement.note,fontSize=13.sp)
    }
}

