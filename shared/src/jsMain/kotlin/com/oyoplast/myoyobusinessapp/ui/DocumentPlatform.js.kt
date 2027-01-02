package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import com.oyoplast.myoyobusinessapp.data.DocCard

private fun pick(done:(String)->Unit){js("globalThis.oyoPickProof(done)")}
private fun view(data:String,done:(String)->Unit){js("globalThis.oyoViewProof(data,done)")}
private fun document(mode:String,title:String,body:String){js("globalThis.oyoDocument(mode,title,body)")}
private fun shareDocCard(mode:String,phone:String,message:String,cardJson:String){js("globalThis.oyoShareDocCard(mode,phone,message,cardJson)")}

@Composable internal actual fun platformProofPicker(): (((String)->Unit)->Unit)? = { done->pick(done) }
@Composable internal actual fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)? = { data, done->view(data){done(it=="yes")} }
@Composable internal actual fun platformDocumentAction(): ((String,String,String)->Unit)? = { mode,title,body->document(mode,title,body) }
@Composable internal actual fun platformDocShareActions(): DocShareActions? = object : DocShareActions {
    override fun sendSms(phone: String, message: String) = shareDocCard("sms", phone, message, "{}")
    override fun sendWhatsApp(phone: String, message: String, card: DocCard) = shareDocCard("whatsapp", phone, message, card.toJson())
    override fun sharePdf(card: DocCard) = shareDocCard("pdf", "", "", card.toJson())
    override fun print(card: DocCard) = shareDocCard("print", "", "", card.toJson())
}
