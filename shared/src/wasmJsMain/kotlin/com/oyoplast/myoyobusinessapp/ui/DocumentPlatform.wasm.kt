package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import com.oyoplast.myoyobusinessapp.data.DocCard

@JsFun("(done) => globalThis.oyoPickProof(done)")
private external fun pick(done:(String)->Unit)
@JsFun("(data,done) => globalThis.oyoViewProof(data,done)")
private external fun view(data:String,done:(String)->Unit)
@JsFun("(mode,title,body) => globalThis.oyoDocument(mode,title,body)")
private external fun document(mode:String,title:String,body:String)
@JsFun("(mode,phone,message,cardJson) => globalThis.oyoShareDocCard(mode,phone,message,cardJson)")
private external fun shareDocCard(mode:String,phone:String,message:String,cardJson:String)

@Composable internal actual fun platformProofPicker(): (((String)->Unit)->Unit)? = { done->pick(done) }
@Composable internal actual fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)? = { data, done->view(data){done(it=="yes")} }
@Composable internal actual fun platformDocumentAction(): ((String,String,String)->Unit)? = { mode,title,body->document(mode,title,body) }
@Composable internal actual fun platformDocShareActions(): DocShareActions? = object : DocShareActions {
    override fun sendSms(phone: String, message: String) = shareDocCard("sms", phone, message, "{}")
    override fun sendWhatsApp(phone: String, message: String, card: DocCard) = shareDocCard("whatsapp", phone, message, card.toJson())
    override fun sharePdf(card: DocCard) = shareDocCard("pdf", "", "", card.toJson())
    override fun print(card: DocCard) = shareDocCard("print", "", "", card.toJson())
}
