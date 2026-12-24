package com.chetsada.boltrate.recognition

interface OfferProfile {
    fun recognize(elements: List<OcrElement>): OfferRecognition
}
