package com.oyoplast.myoyobusinessapp.ui

import android.content.Context
import android.content.pm.PackageManager
import com.oyoplast.myoyobusinessapp.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import kotlin.coroutines.coroutineContext

/** Called by the scheduled Android job only when no activity owns a live repository. */
suspend fun runAndroidBackgroundSnapshots(context:Context) {
    val app=context.applicationContext
    val origin=app.packageManager.getApplicationInfo(app.packageName,PackageManager.GET_META_DATA)
        .metaData?.getString("oyo.connect.origin").orEmpty()
    if(!Regex("https://[A-Za-z0-9.-]+(:[0-9]+)?").matches(origin))return
    if(withContext(Dispatchers.IO){runCatching{deviceSecret(app,"device|read|owner")}.getOrDefault("error")}!="none")return
    val opened=mutableMapOf<String,SqliteBusinessStore>()
    val books=DeviceBooks { slot -> opened.getOrPut(slot){ SqliteBusinessStore(app,privateKey=slot) } }
    suspend fun request(body:JsonObject):Pair<Int,JsonObject> {
        val raw=withContext(Dispatchers.IO){connectJson(origin,body.toString())}
        val code=raw.substringBefore('\n').toIntOrNull()?:0
        val json=runCatching { Json.parseToJsonElement(raw.substringAfter('\n',"{}")) as JsonObject }.getOrDefault(JsonObject(emptyMap()))
        return code to json
    }
    try {
        val ids=(listOf("personal","business")+books.names().map { it.substringBefore(':') }
            .filter { Regex("shop_[a-f0-9]{1,16}_[a-f0-9]{1,16}").matches(it) }).distinct()
            .filter { books.setting("sync.enabled.$it")=="yes" && !books.setting("connect.book.$it").isNullOrBlank() }
        if(ids.isEmpty())return
        val (status,me)=request(buildJsonObject{put("op","me")})
        if(status!=200 || me["googleLinked"]?.jsonPrimitive?.booleanOrNull!=true)return
        val owner=me["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val secret=me["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if(owner.isBlank()||secret.length !in 12..128)return
        for(id in ids){
            coroutineContext.ensureActive()
            if(books.setting("connect.book.$id")!=owner||books.setting("sync.enabled.$id")!="yes")continue
            try {
                val sync=LedgerSync(id,"0".repeat(64),secret,{ wire ->
                    val f=wire.split('|',limit=5)
                    val (code,response)=request(buildJsonObject {
                        put("op","snapshot");put("uid",owner);put("scope",id);put("mode",f[2]);put("revision",f[3].toLong())
                        if(f[2]=="put")put("encrypted",f[4])
                    })
                    if(code==401||code==403)"expired" else if(code!=200)"" else {
                        val state=response["state"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val revision=response["revision"]?.jsonPrimitive?.longOrNull?:0L
                        if(state=="data")"$state|$revision|"+response["encrypted"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        else "$state|$revision"
                    }
                },{str,key->encryptPersonalBackup(str,key)},{str,key->decryptPersonalBackup(str,key)},automatic=false)
                val store=when(id){
                    "personal"->SqliteBusinessStore(app,personal=true)
                    "business"->SqliteBusinessStore(app)
                    else -> SqliteBusinessStore(app,privateKey=id)
                }
                val result=try {
                    if(id=="personal"){
                        val repo=PersonalRepository(store)
                        if(repo.needsSetup)continue
                        sync.tick(null,repo)
                    }else sync.tick(BusinessRepository(store),null)
                }finally{store.close()}
                // Status only, never session credentials or financial data.
                books.saveSetting("sync.last.$id",result.replace('\n',' ').take(180))
            }catch(e:CancellationException){throw e}
            catch(_:Exception){books.saveSetting("sync.last.$id","تعذر إكمال المزامنة الخلفية")}
        }
    }finally{opened.values.forEach{it.close()}}
}
