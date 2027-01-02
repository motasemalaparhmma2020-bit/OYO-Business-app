package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@JsFun("() => !!(globalThis.navigator && navigator.contacts && navigator.contacts.select)")
private external fun jsContactsAvailable(): Boolean

@JsFun("(done) => { if (!(globalThis.navigator && navigator.contacts && navigator.contacts.select)) { done(''); return; } navigator.contacts.select(['name','tel'], {multiple:false}).then(rows => { const r = rows && rows[0]; if (!r) { done(''); return; } const n = (r.name && r.name[0]) || ''; const t = (r.tel && r.tel[0]) || ''; done(String(n) + '\\u0001' + String(t)); }).catch(() => done('')); }")
private external fun jsPickContact(done: (String) -> Unit)

@Composable
internal actual fun platformPhoneContactPicker(): (((String, String) -> Unit) -> Unit)? =
    if (!jsContactsAvailable()) null
    else remember {
        { cb: (String, String) -> Unit ->
            jsPickContact { value ->
                if (value.isNotEmpty()) {
                    val parts = value.split('\u0001')
                    cb(parts.getOrElse(0) { "" }, parts.getOrElse(1) { "" })
                }
            }
        }
    }
