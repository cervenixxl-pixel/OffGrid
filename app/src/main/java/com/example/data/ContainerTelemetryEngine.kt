package com.example.data

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CoolingMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val flowMultiplier: Double,
    val powerFactor: Double,
    val deltaTOffsetC: Double
) {
    ECO(
        label = "Eco Loop",
        shortLabel = "Eco",
        description = "Minimal pump speed for low parasitic draw during light cycling",
        flowMultiplier = 0.68,
        powerFactor = 0.62,
        deltaTOffsetC = 2.1
    ),
    AUTO(
        label = "Auto PID",
        shortLabel = "Auto PID",
        description = "Proportional chilled-glycol tracking around setpoint",
        flowMultiplier = 1.0,
        powerFactor = 1.0,
        deltaTOffsetC = 0.0
    ),
    BOOST(
        label = "Max Chill",
        shortLabel = "Max Chill",
        description = "Full compressor & pump head for high-rate dispatch or heatwaves",
        flowMultiplier = 1.38,
        powerFactor = 1.55,
        deltaTOffsetC = -2.4
    ),
    PRECOOL(
        label = "Pre-Cool",
        shortLabel = "Pre-Cool",
        description = "Sub-cools pack mass by 2.5°C ahead of peak evening OPCOM export",
        flowMultiplier = 1.22,
        powerFactor = 1.28,
        deltaTOffsetC = -1.7
    )
}

enum class RackState(val label: String, val shortLabel: String) {
    ONLINE("Online", "ON"),
    BALANCING("Balancing", "BAL"),
    STANDBY("Standby", "STBY"),
    ISOLATED("Isolated", "ISO")
}

enum class ThermalHealth(val label: String) {
    OPTIMAL("OPTIMAL"),
    WARM("WARM"),
    DERATING("DERATING")
}

@Immutable
data class ContainerStorageConfig(
    val coolingMode: CoolingMode = CoolingMode.AUTO,
    val targetCoolantTempC: Double = 22.0,
    val maxCRate: Double = 0.50,
    val derateTempC: Double = 38.0,
    val activeBalancingEnabled: Boolean = true,
    val preCoolBeforePeakEnabled: Boolean = true,
    val fireInterlockArmed: Boolean = true,
    val isolatedRackIds: Set<Int> = emptySet()
)

@Immutable
data class BatteryRackMetric(
    val rackIndex: Int,
    val code: String,
    val state: RackState,
    val capacityKwh: Double,
    val socPercent: Double,
    val sohPercent: Double,
    val dcVoltageV: Double,
    val currentA: Double,
    val powerKw: Double,
    val avgTempC: Double,
    val minTempC: Double,
    val maxTempC: Double,
    val cellDeltaMv: Int,
    val moduleTempsC: List<Double>
)

@Immutable
data class ThermalLoopTelemetry(
    val health: ThermalHealth,
    val ambientTempC: Double,
    val inletTempC: Double,
    val outletTempC: Double,
    val deltaTC: Double,
    val maxCellTempC: Double,
    val minCellTempC: Double,
    val cellSpreadC: Double,
    val coolantFlowLpm: Double,
    val pumpLoadPercent: Int,
    val compressorLoadPercent: Int,
    val coolantPressureBar: Double,
    val hvacDrawKw: Double,
    val cop: Double,
    val humidityPercent: Int,
    val offGasPpm: Int,
    val aerosolStatus: String,
    val deratingFactor: Double
)

@Immutable
data class ContainerClusterSnapshot(
    val container: BessProfile,
    val architectureLabel: String,
    val nominalDcBusV: Int,
    val totalRacks: Int,
    val onlineRacks: Int,
    val balancingRacks: Int,
    val isolatedRacks: Int,
    val availableEnergyKwh: Double,
    val nominalPowerKw: Double,
    val effectivePowerKw: Double,
    val averageSocPercent: Double,
    val averageSohPercent: Double,
    val maxCellDeltaMv: Int,
    val totalDcCurrentA: Double,
    val racks: List<BatteryRackMetric>,
    val thermal: ThermalLoopTelemetry
)

object ContainerTelemetryEngine {

    private data class RackSpec(
        val rackCount: Int,
        val nominalDcBusV: Int,
        val architecture: String
    )

    private fun specFor(container: BessProfile): RackSpec = when (container.id) {
        "c_215" -> RackSpec(1, 768, "1P240S Liquid-Cooled Cabinet")
        "c_372" -> RackSpec(1, 1331, "1P416S 1500V DC Single Rack")
        "c_500" -> RackSpec(2, 1024, "2× 250 kWh String-PCS Block")
        "c_744" -> RackSpec(2, 1331, "2× 372 kWh 1500V DC Cluster")
        "c_1000" -> RackSpec(4, 1331, "4× 250 kWh 1500V DC Skid")
        "c_1500" -> RackSpec(4, 1331, "4× 375 kWh 20ft ISO Container")
        "c_2000" -> RackSpec(6, 1331, "6× 333 kWh Dual-Loop Container")
        "c_2500" -> RackSpec(8, 1331, "8× 312.5 kWh High-Density BESS")
        "c_3727" -> RackSpec(10, 1331, "10× 372.7 kWh Utility 1500V Block")
        "c_5015" -> RackSpec(12, 1331, "12× 417.9 kWh 5 MWh Liquid BESS")
        else -> {
            val count = (container.capacityKwh / 350.0).roundToInt().coerceIn(1, 12)
            RackSpec(count, if (container.capacityKwh >= 370.0) 1331 else 768, "$count-Rack Liquid-Cooled Cluster")
        }
    }

    fun buildSnapshot(
        container: BessProfile,
        config: ContainerStorageConfig,
        baseSocPercent: Double,
        lastAction: TradeAction,
        slotIndex: Int,
        solarRegion: SolarRegion,
        skyCondition: SkyCondition
    ): ContainerClusterSnapshot {
        val spec = specFor(container)
        val totalRacks = spec.rackCount
        val rackCapacityKwh = container.capacityKwh / totalRacks.toDouble()
        val isolatedSet = config.isolatedRackIds.filter { it in 1..totalRacks }.toSet()
        val activeCount = (totalRacks - isolatedSet.size).coerceAtLeast(0)

        // Diurnal ambient curve aligned with Bucharest / Constanța region and sky state
        val hour = (slotIndex % 96) / 4.0
        val diurnal = sin(((hour - 9.0) / 24.0) * 2.0 * PI)
        val regionBaseC = when (solarRegion) {
            SolarRegion.BUCHAREST -> 23.5
            SolarRegion.CONSTANTA -> 22.0
        }
        val regionSwingC = when (solarRegion) {
            SolarRegion.BUCHAREST -> 6.8
            SolarRegion.CONSTANTA -> 4.6
        }
        val skyHeatOffsetC = when (skyCondition) {
            SkyCondition.CLEAR -> 2.8
            SkyCondition.PARTLY_CLOUDY -> 0.6
            SkyCondition.OVERCAST -> -2.2
            SkyCondition.STORM -> -3.6
        }
        val ambientTempC = (regionBaseC + diurnal * regionSwingC + skyHeatOffsetC).coerceIn(8.0, 41.0)

        val peakPreCoolBias = if (config.preCoolBeforePeakEnabled && hour in 14.0..17.5) -1.8 else 0.0
        val effectiveSetpointC = (
            config.targetCoolantTempC +
                (if (config.coolingMode == CoolingMode.PRECOOL) -2.5 else 0.0) +
                peakPreCoolBias
            ).coerceIn(14.5, 30.0)

        val loadDirection = when (lastAction) {
            TradeAction.BUY -> 1.0
            TradeAction.SELL -> -1.0
            TradeAction.HOLD -> 0.0
        }
        val cRateLoadFraction = when (lastAction) {
            TradeAction.BUY, TradeAction.SELL -> (config.maxCRate / 0.50).coerceIn(0.45, 2.0)
            TradeAction.HOLD -> 0.14
        }
        val redistributionFactor = if (activeCount in 1 until totalRacks) {
            (totalRacks.toDouble() / activeCount.toDouble()).coerceAtMost(1.35)
        } else {
            1.0
        }

        val ambientIngressC = ((ambientTempC - effectiveSetpointC).coerceAtLeast(0.0)) * 0.19
        val thermalLoadRiseC = (2.2 + 4.4 * cRateLoadFraction * redistributionFactor + ambientIngressC + config.coolingMode.deltaTOffsetC)
            .coerceAtLeast(0.8)

        val inletTempC = (effectiveSetpointC + ambientIngressC * 0.25 + (if (config.coolingMode == CoolingMode.ECO) 1.2 else 0.0))
            .coerceIn(14.0, 34.5)

        val slotWave = cos((slotIndex % 96) * 0.27)
        val nominalPowerCapKw = (container.capacityKwh * config.maxCRate).coerceAtMost(container.pcsKw * 1.5)
        val rawClusterPowerKw = if (activeCount == 0) {
            0.0
        } else {
            nominalPowerCapKw * (activeCount.toDouble() / totalRacks.toDouble()) * loadDirection * 0.86
        }

        val draftRacks = (1..totalRacks).map { idx ->
            val phase = idx * 1.17 + container.id.hashCode() * 0.01
            val isIsolated = idx in isolatedSet
            val socOffset = if (config.activeBalancingEnabled) {
                sin(phase + slotWave * 0.2) * 0.7
            } else {
                sin(phase) * 2.4
            }
            val rackSoc = (baseSocPercent + socOffset).coerceIn(5.0, 99.5)
            val soh = (99.4 - ((idx * 17) % 9) * 0.14 - (if (idx == totalRacks && totalRacks >= 4) 0.2 else 0.0))
                .coerceIn(95.0, 99.8)

            // End-of-manifold racks run slightly warmer along the glycol loop
            val manifoldPosition = if (totalRacks == 1) 0.5 else (idx - 1).toDouble() / (totalRacks - 1).toDouble()
            val rackHeatRise = if (isIsolated) {
                ambientIngressC * 0.55 + 0.6
            } else {
                thermalLoadRiseC * (0.80 + manifoldPosition * 0.38) + sin(phase * 1.9 + slotWave) * 0.45
            }
            val avgTemp = (inletTempC + rackHeatRise).coerceIn(14.5, 49.0)

            val moduleTemps = (0 until 8).map { mod ->
                val centerBias = 1.0 - abs(mod - 3.5) / 3.5 // middle pack slots retain slightly more heat
                val spreadScale = if (isIsolated) 0.4 else (0.75 + 0.55 * cRateLoadFraction)
                val jitter = sin(phase * 2.3 + mod * 0.91 + slotWave * 0.3) * 0.28
                (avgTemp - 0.55 * spreadScale + centerBias * 1.15 * spreadScale + jitter)
                    .coerceIn(13.5, 51.0)
            }
            val minTemp = moduleTemps.minOrNull() ?: (avgTemp - 0.6)
            val maxTemp = moduleTemps.maxOrNull() ?: (avgTemp + 0.8)

            val baseDeltaMv = if (config.activeBalancingEnabled) 9 else 23
            val cellDeltaMv = (
                baseDeltaMv +
                    (abs(sin(phase * 1.7)) * (if (config.activeBalancingEnabled) 7.0 else 19.0)) +
                    (if (isIsolated) -4.0 else cRateLoadFraction * 3.5)
                ).roundToInt().coerceIn(4, 58)

            val state = when {
                isIsolated -> RackState.ISOLATED
                config.activeBalancingEnabled && cellDeltaMv >= 14 -> RackState.BALANCING
                lastAction == TradeAction.HOLD -> RackState.STANDBY
                else -> RackState.ONLINE
            }

            // Flat LiFePO4 voltage curve around nominal DC bus scaled to pack SoC and IR drop
            val socNorm = (rackSoc - 50.0) / 50.0
            val irShiftV = if (isIsolated) 0.0 else loadDirection * (spec.nominalDcBusV * 0.018) * cRateLoadFraction
            val dcVoltageV = (spec.nominalDcBusV * (1.0 + socNorm * 0.048) + irShiftV + sin(phase) * 1.4)
                .coerceAtLeast(spec.nominalDcBusV * 0.86)

            val rackPowerKw = if (isIsolated || activeCount == 0) 0.0 else rawClusterPowerKw / activeCount.toDouble()
            val currentA = if (dcVoltageV > 1.0) (rackPowerKw * 1000.0) / dcVoltageV else 0.0

            BatteryRackMetric(
                rackIndex = idx,
                code = String.format(java.util.Locale.US, "R-%02d", idx),
                state = state,
                capacityKwh = rackCapacityKwh,
                socPercent = rackSoc,
                sohPercent = soh,
                dcVoltageV = dcVoltageV,
                currentA = currentA,
                powerKw = rackPowerKw,
                avgTempC = avgTemp,
                minTempC = minTemp,
                maxTempC = maxTemp,
                cellDeltaMv = cellDeltaMv,
                moduleTempsC = moduleTemps
            )
        }

        val maxCellTempC = draftRacks.maxOfOrNull { it.maxTempC } ?: inletTempC
        val minCellTempC = draftRacks.minOfOrNull { it.minTempC } ?: inletTempC
        val cellSpreadC = (maxCellTempC - minCellTempC).coerceAtLeast(0.0)

        val health = when {
            maxCellTempC >= config.derateTempC -> ThermalHealth.DERATING
            maxCellTempC >= config.derateTempC - 4.0 -> ThermalHealth.WARM
            else -> ThermalHealth.OPTIMAL
        }
        val deratingFactor = when (health) {
            ThermalHealth.OPTIMAL -> 1.0
            ThermalHealth.WARM -> 0.92
            ThermalHealth.DERATING -> {
                val excess = (maxCellTempC - config.derateTempC).coerceAtLeast(0.0)
                (0.76 - excess * 0.06).coerceIn(0.40, 0.76)
            }
        }

        val deltaTC = (
            (1.6 + 2.5 * cRateLoadFraction + ambientIngressC * 0.35) /
                config.coolingMode.flowMultiplier.coerceAtLeast(0.5)
            ).coerceIn(1.1, 7.8)
        val outletTempC = (inletTempC + deltaTC).coerceAtMost(maxCellTempC + 0.9)

        val baseFlowPerRackLpm = 14.5
        val coolantFlowLpm = if (activeCount == 0) {
            totalRacks * 2.8
        } else {
            totalRacks * baseFlowPerRackLpm * config.coolingMode.flowMultiplier * (0.72 + 0.28 * cRateLoadFraction.coerceAtMost(1.5))
        }
        val pumpLoadPercent = (
            (32.0 + 28.0 * cRateLoadFraction) * config.coolingMode.flowMultiplier *
                if (activeCount == 0) 0.28 else 1.0
            ).roundToInt().coerceIn(12, 100)
        val compressorLoadPercent = (
            (20.0 + (ambientTempC - effectiveSetpointC).coerceAtLeast(0.0) * 3.1 + 18.0 * cRateLoadFraction) *
                config.coolingMode.powerFactor *
                if (activeCount == 0) 0.22 else 1.0
            ).roundToInt().coerceIn(8, 100)
        val coolantPressureBar = (1.65 + (pumpLoadPercent / 100.0) * 0.95).coerceIn(1.4, 2.9)

        val ratedHvacKw = (container.capacityKwh / 1000.0 * 11.5).coerceAtLeast(2.8)
        val hvacDrawKw = ratedHvacKw * (compressorLoadPercent * 0.72 + pumpLoadPercent * 0.28) / 100.0
        val cop = (3.65 - (ambientTempC - 20.0).coerceAtLeast(0.0) * 0.045).coerceIn(2.1, 4.1)

        val humidityPercent = when (solarRegion) {
            SolarRegion.CONSTANTA -> 48
            SolarRegion.BUCHAREST -> 39
        } + when (skyCondition) {
            SkyCondition.OVERCAST -> 7
            SkyCondition.STORM -> 14
            else -> 0
        }
        val offGasPpm = if (health == ThermalHealth.DERATING) 14 else 6
        val aerosolStatus = if (config.fireInterlockArmed) "ARMED · AUTO TRIP" else "BYPASS · MANUAL"

        val activeRacks = draftRacks.filter { it.state != RackState.ISOLATED }
        val availableEnergyKwh = activeRacks.sumOf { it.capacityKwh * (it.socPercent / 100.0) }
        val effectivePowerKw = nominalPowerCapKw * (activeCount.toDouble() / totalRacks.toDouble()) * deratingFactor
        val avgSoc = if (activeRacks.isNotEmpty()) activeRacks.map { it.socPercent }.average() else 0.0
        val avgSoh = draftRacks.map { it.sohPercent }.average()
        val maxDeltaMv = draftRacks.maxOfOrNull { it.cellDeltaMv } ?: 0
        val totalCurrentA = draftRacks.sumOf { it.currentA }

        return ContainerClusterSnapshot(
            container = container,
            architectureLabel = spec.architecture,
            nominalDcBusV = spec.nominalDcBusV,
            totalRacks = totalRacks,
            onlineRacks = activeCount,
            balancingRacks = draftRacks.count { it.state == RackState.BALANCING },
            isolatedRacks = isolatedSet.size,
            availableEnergyKwh = availableEnergyKwh,
            nominalPowerKw = nominalPowerCapKw,
            effectivePowerKw = effectivePowerKw,
            averageSocPercent = avgSoc,
            averageSohPercent = avgSoh,
            maxCellDeltaMv = maxDeltaMv,
            totalDcCurrentA = totalCurrentA,
            racks = draftRacks,
            thermal = ThermalLoopTelemetry(
                health = health,
                ambientTempC = ambientTempC,
                inletTempC = inletTempC,
                outletTempC = outletTempC,
                deltaTC = deltaTC,
                maxCellTempC = maxCellTempC,
                minCellTempC = minCellTempC,
                cellSpreadC = cellSpreadC,
                coolantFlowLpm = coolantFlowLpm,
                pumpLoadPercent = pumpLoadPercent,
                compressorLoadPercent = compressorLoadPercent,
                coolantPressureBar = coolantPressureBar,
                hvacDrawKw = hvacDrawKw,
                cop = cop,
                humidityPercent = humidityPercent,
                offGasPpm = offGasPpm,
                aerosolStatus = aerosolStatus,
                deratingFactor = deratingFactor
            )
        )
    }
}
