package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.model.ScanRequestResult

class RequestScanUseCase(private val repository: WifiScanRepository) {
    suspend operator fun invoke(): ScanRequestResult = repository.requestScan()
}
