package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
private fun pick(done:(String)->Unit){js("globalThis.oyoPickProof(done)")}
private fun view(data:String,done:(String)->Unit){js("globalThis.oyoViewProof(data,done)")}
private fun document(mode:String,title:String,body:String){js("globalThis.oyoDocument(mode,title,body)")}

@Composable internal actual fun platformProofPicker(): (((String)->Unit)->Unit)? = { done->pick(done) }
@Composable internal actual fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)? = { data, done->view(data){done(it=="yes")} }
@Composable internal actual fun platformDocumentAction(): ((String,String,String)->Unit)? = { mode,title,body->document(mode,title,body) }
