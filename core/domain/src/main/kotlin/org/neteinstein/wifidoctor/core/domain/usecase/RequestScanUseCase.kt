package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.ScanRequestResult

class RequestScanUseCase(private val repository: WifiScanRepository) {
    suspend operator fun invoke(): ScanRequestResult = repository.requestScan()
}
