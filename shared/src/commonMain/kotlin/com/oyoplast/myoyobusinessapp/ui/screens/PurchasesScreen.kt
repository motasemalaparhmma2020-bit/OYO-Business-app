package com.oyoplast.myoyobusinessapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oyoplast.myoyobusinessapp.data.BusinessRepository
import com.oyoplast.myoyobusinessapp.data.BusinessRepository.FundsAccount
import com.oyoplast.myoyobusinessapp.model.Contact
import com.oyoplast.myoyobusinessapp.model.InvoiceItem
import com.oyoplast.myoyobusinessapp.ui.theme.OyoCss
import com.oyoplast.myoyobusinessapp.ui.theme.OyoRadius


@Composable
fun PurchasesScreen(repository: BusinessRepository, contacts: (() -> Unit)? = null, inventory: (() -> Unit)? = null) {
    var multi by remember { mutableStateOf(false) }
    if (multi) { MultiCurrencyInvoiceScreen(repository, false, { multi = false }); return }
    var supplierId by remember { mutableStateOf<String?>(null) }
    var productId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("0") }
    var funds by remember { mutableStateOf(FundsAccount.CASH) }
    var message by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val lines=remember { mutableStateListOf<InvoiceItem>() }
    val suppliers=repository.contacts.filter{it.type==Contact.ContactType.SUPPLIER}
    val supplier=suppliers.find{it.id==supplierId}
    val product=repository.products.find{it.id==productId}
    // OYO-TAX-02: the banner, the dialog and the save guard all use the posted total (VAT included).
    val preview=repository.previewPurchaseTotals(lines.toList())
    val total=preview?.total
    val paidMinor=paid.toLongOrNull()?.takeIf{it in 0L..Long.MAX_VALUE/100L}?.times(100)
    val q=quantity.toDoubleOrNull()
    val unit=price.toLongOrNull()?.takeIf{it in 1L..Long.MAX_VALUE/100L}?.times(100)
    val rawTotal=if(q!=null&&unit!=null)q*unit else Double.NaN
    val validLine=product!=null&&q!=null&&q.isFinite()&&q>0&&unit!=null&&rawTotal.isFinite()&&rawTotal>=1&&rawTotal<Long.MAX_VALUE.toDouble()&&lines.none{it.productId==productId}
    val canSave=supplier!=null&&lines.isNotEmpty()&&total!=null&&paidMinor!=null&&paidMinor in 0L..total&&(paidMinor==0L||paidMinor<=repository.fundsBalance(funds))
    Column(Modifier.fillMaxSize().background(OyoCss.background)){
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            AmountBanner("إجمالي فاتورة الشراء",total?.rials()?:"—","receipt")
            Panel(Modifier.fillMaxWidth()){
                Heading("المورد")
                if(suppliers.isEmpty()){
                    Text("أضف موردًا قبل إنشاء فاتورة.")
                    if(contacts!=null)OutlinedButton(onClick=contacts){Text("إضافة مورد")}
                }else{
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        suppliers.forEach{sup->OyoChip(sup.name,sup.id==supplierId){supplierId=sup.id}}
                    }
                    if(supplier!=null)Text("الرصيد قبل الفاتورة: "+supplier.balance.rials(),color=OyoCss.mutedForeground)
                }
            }
            Panel(Modifier.fillMaxWidth()){
                Heading("أصناف الفاتورة")
                lines.forEach{item->
                    Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Text(item.productName,fontWeight=FontWeight.SemiBold)
                            Text("${item.quantity} × ${item.unitPrice.rials()}",fontSize=12.sp,color=OyoCss.mutedForeground)
                        }
                        Text(item.total.rials(),fontWeight=FontWeight.Bold)
                        TextButton(onClick={lines.remove(item)}){Text("حذف")}
                    }
                    HorizontalDivider()
                }
                if(repository.products.isEmpty()){
                    Text("أضف صنفًا إلى المخزون.")
                    if(inventory!=null)OutlinedButton(onClick=inventory){Text("فتح المخزون")}
                }else{
                    OutlinedTextField(query,{query=it.take(100)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("بحث عن صنف")})
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        repository.products.filter{it.name.contains(query,true)||it.barcode.contains(query)}.forEach{prod->
                            OyoChip(prod.name,productId==prod.id){productId=prod.id;price=(prod.buyPrice/100).toString()}
                        }
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedTextField(quantity,{quantity=it.take(14)},modifier=Modifier.weight(1f),singleLine=true,label={Text("الكمية")})
                        OutlinedTextField(price,{price=it.take(14)},modifier=Modifier.weight(1f),singleLine=true,label={Text("سعر الوحدة ر.ي")})
                    }
                    OutlinedButton(onClick={
                        if(validLine&&product!=null&&q!=null&&unit!=null){
                            lines.add(InvoiceItem(product.id,product.name,q,unit,rawTotal.toLong()))
                            quantity="";productId=null;price="";query="";message=""
                        }
                    },enabled=validLine,modifier=Modifier.fillMaxWidth()){Text("إضافة الصنف للفاتورة")}
                    if(productId!=null&&lines.any{it.productId==productId})Text("الصنف موجود؛ احذفه ثم أعد إدخاله بالكمية المطلوبة.",fontSize=12.sp)
                }
            }
            Panel(Modifier.fillMaxWidth()){
                Heading("الدفع")
                OutlinedTextField(paid,{paid=it.take(14)},modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("المدفوع بالريال")})
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    FundsAccount.entries.forEach{option->OyoChip(option.title,funds==option){funds=option}}
                }
                Text("رصيد حساب الدفع: "+repository.fundsBalance(funds).rials(),color=OyoCss.mutedForeground,fontSize=13.sp)
                if(preview!=null&&repository.taxRateBp>0L){
                    Text("الإجمالي قبل الضريبة: "+preview.subtotal.rials(),color=OyoCss.mutedForeground,fontSize=13.sp)
                    Text("ضريبة القيمة المضافة: "+preview.tax.rials(),color=OyoCss.mutedForeground,fontSize=13.sp)
                }
                Text("المتبقي للمورد: "+(if(total!=null&&paidMinor!=null&&paidMinor<=total)(total-paidMinor).rials() else "—"),fontWeight=FontWeight.Bold)
            }
            if(message.isNotBlank())Text(message,color=if(message.contains("تم"))OyoCss.success else OyoCss.destructive)
            TextButton(onClick={multi=true}){Text("خيارات فاتورة متعددة العملات")}
        }
        Surface(tonalElevation=2.dp){
            Column(Modifier.fillMaxWidth().padding(12.dp)){
                if(!canSave) Text(when {supplier==null->"اختر المورد أولًا";lines.isEmpty()->"أضف صنفًا إلى الفاتورة";total==null->"الإجمالي يتجاوز الحد";paidMinor==null->"راجع المبلغ المدفوع";paidMinor>total->"المدفوع أكبر من الإجمالي";else->"رصيد حساب الدفع غير كافٍ"},color=OyoCss.mutedForeground,fontSize=12.sp)
                BigButton(onClick={confirm=true},enabled=canSave,modifier=Modifier.fillMaxWidth()){Text("مراجعة وحفظ الفاتورة",fontWeight=FontWeight.Bold)}
            }
        }
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("تأكيد فاتورة الشراء")},text={Text(
        (supplier?.name.orEmpty())+"\n"+lines.size+" صنف • "+(total?.rials()?:"—")+
            (if(preview!=null&&preview.tax>0L)"\nمنها ضريبة: "+preview.tax.rials() else "")+
            "\nسيضاف المخزون وتُرحّل المبالغ إلى الحسابات.")},
        confirmButton={TextButton(enabled=canSave,onClick={
            confirm=false
            if(supplier!=null&&paidMinor!=null&&canSave){
                if(repository.processPurchase(supplier.id,supplier.name,lines.toList(),paidMinor,funds)){
                    lines.clear();paid="0";message="تم حفظ الفاتورة وتحديث المخزون"
                }else message="تعذر حفظ الفاتورة؛ راجع القيم والرصيد."
            }
        }){Text("حفظ")}},dismissButton={TextButton(onClick={confirm=false}){Text("رجوع")}})
}
