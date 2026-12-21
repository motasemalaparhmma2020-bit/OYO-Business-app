package com.oyoplast.myoyobusinessapp.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

@Composable internal actual fun platformProofPicker(): (((String)->Unit)->Unit)? = null
@Composable internal actual fun platformProofViewer(): ((String,(Boolean)->Unit)->Unit)? = null

@Composable internal actual fun platformDocumentAction(): ((String,String,String)->Unit)? {
    val context=LocalContext.current
    return { mode,title,body ->
        val pages=layoutPages(title,body)
        if(mode=="print"){
            val manager=context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print("OYO",object:PrintDocumentAdapter(){
                override fun onLayout(oldAttributes:PrintAttributes?,newAttributes:PrintAttributes?,
                    cancellationSignal:CancellationSignal,callback:LayoutResultCallback,extras:android.os.Bundle?){
                    if(cancellationSignal.isCanceled){callback.onLayoutCancelled();return}
                    callback.onLayoutFinished(PrintDocumentInfo.Builder("oyo-document.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pages.size).build(),true)
                }
                override fun onWrite(requested:Array<out PageRange>,destination:ParcelFileDescriptor,
                    cancellationSignal:CancellationSignal,callback:WriteResultCallback){
                    if(cancellationSignal.isCanceled){callback.onWriteCancelled();return}
                    try{
                        val selected=pages.indices.filter { index->requested.any { index in it.start..it.end } }
                        if(selected.isEmpty()){callback.onWriteFailed("لا توجد صفحات");return}
                        FileOutputStream(destination.fileDescriptor).use { writeDocument(it,pages,selected) }
                        if(cancellationSignal.isCanceled)callback.onWriteCancelled()
                        else callback.onWriteFinished(selected.map { PageRange(it,it) }.toTypedArray())
                    }catch(e:Exception){callback.onWriteFailed("تعذر إنشاء PDF")}
                }
            },PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
        }else{
            val directory=File(context.cacheDir,"oyo-documents").apply{mkdirs()}
            directory.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000L }?.forEach { it.delete() }
            val file=File.createTempFile("oyo-", ".pdf",directory)
            FileOutputStream(file).use { writeDocument(it,pages,pages.indices.toList()) }
            val uri=FileProvider.getUriForFile(context,context.packageName+".productmedia",file)
            val intent=Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData=android.content.ClipData.newRawUri("OYO PDF",uri)
            context.startActivity(Intent.createChooser(intent,"مشاركة مستند أويو"))
        }
    }
}

private fun layoutPages(title:String,body:String):List<List<StaticLayout>> {
    val rows=listOf("OYO Business OS",title.take(160),"")+body.take(40000).lines().flatMap { it.chunked(500).ifEmpty{listOf("")} }
    val pages=mutableListOf<MutableList<StaticLayout>>(mutableListOf())
    var height=0
    for((index,row) in rows.withIndex()){
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color=android.graphics.Color.BLACK
            textSize=if(index<2)19f else 13f
            typeface=Typeface.create("sans-serif",if(index<2)Typeface.BOLD else Typeface.NORMAL)
        }
        val layout=StaticLayout.Builder.obtain(row,0,row.length,515,paint).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL).setIncludePad(true).build()
        if(height+layout.height+5>740&&pages.last().isNotEmpty()){
            pages.add(mutableListOf());height=0
        }
        pages.last().add(layout);height+=layout.height+5
    }
    return pages
}

private fun writeDocument(output:OutputStream,pages:List<List<StaticLayout>>,selected:List<Int>) {
    val pdf=PdfDocument()
    try{
        selected.forEach { index ->
            val page=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,index+1).create())
            var y=46f
            pages[index].forEach { layout ->
                page.canvas.save();page.canvas.translate(40f,y);layout.draw(page.canvas);page.canvas.restore()
                y+=layout.height+5
            }
            pdf.finishPage(page)
        }
        pdf.writeTo(output)
    }finally{pdf.close()}
}
