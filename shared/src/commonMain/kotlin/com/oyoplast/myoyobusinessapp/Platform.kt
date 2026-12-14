package com.oyoplast.myoyobusinessapp

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
