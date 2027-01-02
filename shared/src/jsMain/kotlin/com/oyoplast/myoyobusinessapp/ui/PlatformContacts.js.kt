package com.oyoplast.myoyobusinessapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

private fun jsContactsAvailable(): Boolean =
    js("!!(globalThis.navigator && navigator.contacts && navigator.contacts.select)") as Boolean

private fun jsPickContact(done: (String) -> Unit) {
    js("""
        if (!(globalThis.navigator && navigator.contacts && navigator.contacts.select)) { done(''); return; }
        navigator.contacts.select(['name','tel'], {multiple:false}).then(function(rows) {
            var r = rows && rows[0];
            if (!r) { done(''); return; }
            var n = (r.name && r.name[0]) || '';
            var t = (r.tel && r.tel[0]) || '';
            done(String(n) + '\u0001' + String(t));
        }).catch(function() { done(''); });
    """)
}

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
