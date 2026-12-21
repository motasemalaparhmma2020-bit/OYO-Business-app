package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable

@JsFun("(done) => globalThis.oyoPickProof(done)")
private external fun pick(done:(String)->Unit)
@JsFun("(data,done) => globalThis.oyoViewProof(data,done)")
private external fun view(data:String,done:(String)->Unit)
@JsFun("(mode,title,body) => globalThis.oyoDocument(mode,title,body)")
private external fun document(mode:String,title:String,body:String)

@Composable internal actual fun platformProofPicker(): (((String)->Unit)->Unit)? = { done->pick(done) }
@Composable internal actual fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)? = { data, done->view(data){done(it=="yes")} }
@Composable internal actual fun platformDocumentAction(): ((String,String,String)->Unit)? = { mode,title,body->document(mode,title,body) }
