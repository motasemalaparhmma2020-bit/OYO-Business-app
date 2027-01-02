package com.oyoplast.myoyobusinessapp.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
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
import com.oyoplast.myoyobusinessapp.data.DocCard
import com.oyoplast.myoyobusinessapp.data.DocShareTemplate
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
            intent.clipData=ClipData.newRawUri("OYO PDF",uri)
            context.startActivity(Intent.createChooser(intent,"مشاركة مستند أويو"))
        }
    }
}

@Composable internal actual fun platformDocShareActions(): DocShareActions? {
    val context = LocalContext.current
    return object : DocShareActions {
        override fun sendSms(phone: String, message: String) {
            val clean = DocShareTemplate.cleanPhoneForIntent(phone)
            val uri = Uri.parse(if (clean.isNotEmpty()) "smsto:+$clean" else "smsto:")
            // Opens the phone's SMS app pre-filled; requires NO SEND_SMS permission.
            val intent = Intent(Intent.ACTION_SENDTO, uri)
                .putExtra("sms_body", message)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        override fun sendWhatsApp(phone: String, message: String, card: DocCard) {
            val file = saveTempFile(context, ".png") { out ->
                val bmp = renderDocCardBitmap(card, 1080)
                try { bmp.compress(Bitmap.CompressFormat.PNG, 95, out) } finally { bmp.recycle() }
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".productmedia", file)
            val clean = DocShareTemplate.cleanPhoneForIntent(phone)
            val installed = listOf("com.whatsapp.w4b", "com.whatsapp").filter { pkg ->
                runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
            }
            fun shareIntent(pkg: String?): Intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                if (clean.isNotEmpty()) putExtra("jid", "$clean@s.whatsapp.net")
                if (pkg != null) `package` = pkg
                clipData = ClipData.newRawUri("OYO Document", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            when (installed.size) {
                1 -> context.startActivity(shareIntent(installed.first()))
                2 -> {
                    val chooser = Intent.createChooser(shareIntent(installed.first()), "إرسال عبر واتساب")
                        .putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(shareIntent(installed.last())))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                }
                else -> {
                    val chooser = Intent.createChooser(shareIntent(null), "مشاركة صورة المستند")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                }
            }
        }

        override fun sharePdf(card: DocCard) {
            val file = saveTempFile(context, ".pdf") { out -> writeDocCardPdf(out, card) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".productmedia", file)
            val intent = Intent(Intent.ACTION_SEND)
                .setType("application/pdf")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.clipData = ClipData.newRawUri("OYO PDF", uri)
            context.startActivity(Intent.createChooser(intent, "مشاركة PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        override fun print(card: DocCard) {
            val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            manager.print("OYO-${card.number}", object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal, callback: LayoutResultCallback, extras: android.os.Bundle?
                ) {
                    if (cancellationSignal.isCanceled) { callback.onLayoutCancelled(); return }
                    callback.onLayoutFinished(
                        PrintDocumentInfo.Builder("oyo-${card.number}.pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1).build(), true
                    )
                }
                override fun onWrite(
                    requested: Array<out PageRange>, destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal, callback: WriteResultCallback
                ) {
                    if (cancellationSignal.isCanceled) { callback.onWriteCancelled(); return }
                    try {
                        FileOutputStream(destination.fileDescriptor).use { writeDocCardPdf(it, card) }
                        if (cancellationSignal.isCanceled) callback.onWriteCancelled()
                        else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (_: Exception) {
                        callback.onWriteFailed("تعذر إنشاء PDF")
                    }
                }
            }, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
        }
    }
}

private fun saveTempFile(context: Context, ext: String, writer: (OutputStream) -> Unit): File {
    val directory = File(context.cacheDir, "oyo-documents").apply { mkdirs() }
    directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach { it.delete() }
    val file = File.createTempFile("oyo-", ext, directory)
    FileOutputStream(file).use { writer(it) }
    return file
}

private fun makeLayout(text: String, width: Int, size: Float, bold: Boolean = false, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, rtl: Boolean = true): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(31, 41, 55)
        textSize = size
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val dir = if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(16))
        .setAlignment(align).setTextDirection(dir).setIncludePad(true).build()
}

private fun measureDocCardHeight(card: DocCard, width: Int, pad: Int, s: Float): Int {
    val inner = width - pad * 2
    val headerColW = (inner * 0.37f).toInt()
    val arH = makeLayout(listOf(card.letterhead.nameAr, card.letterhead.addressAr, card.letterhead.phones).filter { it.isNotBlank() }.joinToString("\n"), headerColW, 13f * s, false, Layout.Alignment.ALIGN_NORMAL, true).height
    val enH = makeLayout(listOf(card.letterhead.nameEn, card.letterhead.addressEn, card.letterhead.phones).filter { it.isNotBlank() }.joinToString("\n"), headerColW, 12f * s, false, Layout.Alignment.ALIGN_NORMAL, false).height
    val headerBoxH = maxOf(arH, enH, (58f * s).toInt()) + (20f * s).toInt()
    val rowW = intArrayOf((inner * 0.28f).toInt(), (inner * 0.36f).toInt(), (inner * 0.22f).toInt(), inner - (inner * 0.86f).toInt())
    var tableH = (32f * s).toInt()
    card.rows.forEach { r ->
        val h1 = makeLayout(r.account, rowW[0] - (8 * s).toInt(), 12f * s).height
        val h2 = makeLayout(r.note, rowW[1] - (8 * s).toInt(), 12f * s).height
        val h3 = makeLayout(r.amount, rowW[2] - (8 * s).toInt(), 12f * s).height
        tableH += maxOf(h1, h2, h3, (28f * s).toInt()) + (14f * s).toInt()
    }
    return pad * 2 + headerBoxH + (86f * s).toInt() + tableH + (150f * s).toInt()
}

private fun drawDocCard(canvas: Canvas, card: DocCard, width: Int, pad: Int, s: Float) {
    canvas.drawColor(android.graphics.Color.WHITE)
    val inner = width - pad * 2
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(31, 41, 55)
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * s
    }
    val fillHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(241, 245, 249)
        style = Paint.Style.FILL
    }
    val bluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(22, 119, 255)
        textSize = 24f * s
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    var y = pad.toFloat()

    // Bilingual header box: English left, logo center, Arabic right.
    val colW = (inner * 0.37f).toInt()
    val arText = listOf(card.letterhead.nameAr, card.letterhead.addressAr, card.letterhead.phones).filter { it.isNotBlank() }.joinToString("\n")
    val enText = listOf(card.letterhead.nameEn, card.letterhead.addressEn, card.letterhead.phones).filter { it.isNotBlank() }.joinToString("\n")
    val arLayout = makeLayout(arText, colW - (12 * s).toInt(), 12.5f * s, false, Layout.Alignment.ALIGN_NORMAL, true)
    val enLayout = makeLayout(enText, colW - (12 * s).toInt(), 11.5f * s, false, Layout.Alignment.ALIGN_NORMAL, false)
    val boxH = maxOf(arLayout.height, enLayout.height, (58f * s).toInt()) + 18f * s
    canvas.drawRect(RectF(pad.toFloat(), y, (width - pad).toFloat(), y + boxH), border)
    canvas.save(); canvas.translate((pad + 8 * s), y + 9 * s); enLayout.draw(canvas); canvas.restore()
    canvas.save(); canvas.translate((width - pad - colW + 4 * s), y + 9 * s); arLayout.draw(canvas); canvas.restore()
    canvas.drawText(card.letterhead.logoText.take(6), width / 2f, y + boxH / 2f + 8f * s, bluePaint)
    y += boxH + 14f * s

    // Metadata line: number + account right, doc type center, date + amount left.
    val metaRight = makeLayout("رقم المستند: ${card.number}\n${card.accountHeader}", (inner * 0.38f).toInt(), 12.5f * s, true, Layout.Alignment.ALIGN_NORMAL, true)
    val metaLeft = makeLayout("التاريخ: ${card.date}\nالمبلغ: ${card.totalAmountText}", (inner * 0.36f).toInt(), 12.5f * s, true, Layout.Alignment.ALIGN_OPPOSITE, true)
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(17, 24, 39)
        textSize = 16.5f * s
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    canvas.save(); canvas.translate((width - pad - (inner * 0.38f)), y); metaRight.draw(canvas); canvas.restore()
    canvas.save(); canvas.translate(pad.toFloat(), y); metaLeft.draw(canvas); canvas.restore()
    canvas.drawText(card.docType, width / 2f, y + 32f * s, titlePaint)
    y += maxOf(metaRight.height, metaLeft.height, (44f * s).toInt()) + 12f * s

    // 4-column table (RTL order: الحساب right → البيان → المبلغ → العملة left).
    val wCur = (inner * 0.14f).toInt()
    val wAmt = (inner * 0.22f).toInt()
    val wNote = (inner * 0.36f).toInt()
    val wAcc = inner - wCur - wAmt - wNote
    val x0 = pad.toFloat()
    val x1 = x0 + wCur
    val x2 = x1 + wAmt
    val x3 = x2 + wNote
    val x4 = (width - pad).toFloat()
    val headerH = 30f * s
    canvas.drawRect(RectF(x0, y, x4, y + headerH), fillHeader)
    canvas.drawRect(RectF(x0, y, x4, y + headerH), border)
    canvas.drawLine(x1, y, x1, y + headerH, border)
    canvas.drawLine(x2, y, x2, y + headerH, border)
    canvas.drawLine(x3, y, x3, y + headerH, border)
    val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(17, 24, 39)
        textSize = 12.5f * s
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("العملة", (x0 + x1) / 2f, y + 20f * s, hdrPaint)
    canvas.drawText("المبلغ", (x1 + x2) / 2f, y + 20f * s, hdrPaint)
    canvas.drawText("البيان", (x2 + x3) / 2f, y + 20f * s, hdrPaint)
    canvas.drawText("الحساب", (x3 + x4) / 2f, y + 20f * s, hdrPaint)
    y += headerH

    card.rows.forEach { r ->
        val lCur = makeLayout(r.currency, wCur - (8 * s).toInt(), 11.5f * s, false, Layout.Alignment.ALIGN_CENTER, false)
        val lAmt = makeLayout(r.amount, wAmt - (8 * s).toInt(), 12f * s, true, Layout.Alignment.ALIGN_CENTER, false)
        val lNote = makeLayout(r.note, wNote - (10 * s).toInt(), 11.5f * s, false, Layout.Alignment.ALIGN_CENTER, true)
        val lAcc = makeLayout(r.account, wAcc - (10 * s).toInt(), 11.5f * s, false, Layout.Alignment.ALIGN_NORMAL, true)
        val rh = maxOf(lCur.height, lAmt.height, lNote.height, lAcc.height, (28f * s).toInt()) + 12f * s
        canvas.drawRect(RectF(x0, y, x4, y + rh), border)
        canvas.drawLine(x1, y, x1, y + rh, border)
        canvas.drawLine(x2, y, x2, y + rh, border)
        canvas.drawLine(x3, y, x3, y + rh, border)
        canvas.save(); canvas.translate(x0 + 4 * s, y + 6 * s); lCur.draw(canvas); canvas.restore()
        canvas.save(); canvas.translate(x1 + 4 * s, y + 6 * s); lAmt.draw(canvas); canvas.restore()
        canvas.save(); canvas.translate(x2 + 5 * s, y + 6 * s); lNote.draw(canvas); canvas.restore()
        canvas.save(); canvas.translate(x3 + 5 * s, y + 6 * s); lAcc.draw(canvas); canvas.restore()
        y += rh
    }
    y += 14f * s

    if (card.balanceLine.isNotBlank()) {
        val bal = makeLayout("* ${card.balanceLine}", inner, 13f * s, true, Layout.Alignment.ALIGN_NORMAL, true)
        canvas.save(); canvas.translate(pad.toFloat(), y); bal.draw(canvas); canvas.restore()
        y += bal.height + 24f * s
    }
    if (card.showSignature) {
        val sigRight = makeLayout("توقيع أمين الصندوق\n\n________________", (inner * 0.4f).toInt(), 12.5f * s, false, Layout.Alignment.ALIGN_CENTER, true)
        val sigLeft = makeLayout("توقيع المستلم\n\n________________", (inner * 0.4f).toInt(), 12.5f * s, false, Layout.Alignment.ALIGN_CENTER, true)
        canvas.save(); canvas.translate((width - pad - inner * 0.4f), y); sigRight.draw(canvas); canvas.restore()
        canvas.save(); canvas.translate(pad.toFloat(), y); sigLeft.draw(canvas); canvas.restore()
        y += maxOf(sigRight.height, sigLeft.height) + 14f * s
    }
    val foot = makeLayout("صفحة 1/1 — ${card.date}", inner, 9.5f * s, false, Layout.Alignment.ALIGN_CENTER, true)
    canvas.save(); canvas.translate(pad.toFloat(), y); foot.draw(canvas); canvas.restore()
}

private fun renderDocCardBitmap(card: DocCard, width: Int): Bitmap {
    val s = width / 595f
    val pad = (24 * s).toInt()
    val height = measureDocCardHeight(card, width, pad, s).coerceAtLeast((360 * s).toInt())
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    drawDocCard(Canvas(bmp), card, width, pad, s)
    return bmp
}

private fun writeDocCardPdf(output: OutputStream, card: DocCard) {
    val width = 595
    val pad = 30
    val height = maxOf(measureDocCardHeight(card, width, pad, 1f), 420)
    val pdf = PdfDocument()
    try {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, maxOf(height, 842), 1).create())
        drawDocCard(page.canvas, card, width, pad, 1f)
        pdf.finishPage(page)
        pdf.writeTo(output)
    } finally {
        pdf.close()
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
        val layout=StaticLayout.Builder.obtain(row,0,row.length,paint,515).setAlignment(Layout.Alignment.ALIGN_NORMAL)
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
    }finally{
        pdf.close()
    }
}
