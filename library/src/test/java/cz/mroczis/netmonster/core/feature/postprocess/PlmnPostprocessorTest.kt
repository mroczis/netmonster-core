package cz.mroczis.netmonster.core.feature.postprocess

import cz.mroczis.netmonster.core.db.BandTableNr
import cz.mroczis.netmonster.core.model.Network
import cz.mroczis.netmonster.core.model.cell.CellGsm
import cz.mroczis.netmonster.core.model.cell.CellLte
import cz.mroczis.netmonster.core.model.cell.CellNr
import cz.mroczis.netmonster.core.model.cell.ICell
import cz.mroczis.netmonster.core.model.connection.NoneConnection
import cz.mroczis.netmonster.core.model.connection.PrimaryConnection
import cz.mroczis.netmonster.core.model.signal.SignalGsm
import cz.mroczis.netmonster.core.model.signal.SignalLte
import cz.mroczis.netmonster.core.model.signal.SignalNr
import io.kotlintest.shouldBe
import io.kotlintest.specs.FreeSpec

class PlmnPostprocessorTest : FreeSpec({

    val postprocessor = PlmnPostprocessor()

    "LTE neighbour" {
        val cells = mutableListOf<ICell>().apply {
            add(
                CellLte(
                    network = Network.map("23001"),
                    eci = 218155868,
                    tac = 29510,
                    pci = 345,
                    band = null,
                    bandwidth = null,
                    signal = SignalLte(-51, -87.0, null, null, null, null),
                    connectionStatus = NoneConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                    aggregatedBands = emptyList(),
                )
            )

            add(
                CellLte(
                    network = null,
                    eci = null,
                    tac = null,
                    pci = 346,
                    band = null,
                    bandwidth = null,
                    signal = SignalLte(-63, -101.0, null, null, null, null),
                    connectionStatus = NoneConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                    aggregatedBands = emptyList(),
                )
            )
        }

        val result = postprocessor.postprocess(cells)
            .filterIsInstance(CellLte::class.java)
        result.size shouldBe 2

        val plmns = result.map { it.network }.distinct()
        plmns.size shouldBe 1
        plmns[0] shouldBe Network.map("23001")
    }

    "GSM using LAC" {
        val cells = mutableListOf<ICell>().apply {
            // Primary cells - 2 providers
            add(
                CellGsm(
                    network = Network.map("23001"),
                    cid = 1,
                    lac = 1,
                    bsic = 1,
                    band = null,
                    signal = SignalGsm(-51, null, null),
                    connectionStatus = PrimaryConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                )
            )

            add(
                CellGsm(
                    network = Network.map("23002"),
                    cid = 1000,
                    lac = 1000,
                    bsic = 55,
                    band = null,
                    signal = SignalGsm(-51, null, null),
                    connectionStatus = PrimaryConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                )
            )

            // Neighbouring cells - 2 different LACs
            add(
                CellGsm(
                    network = null,
                    cid = 2,
                    lac = 1,
                    bsic = 2,
                    band = null,
                    signal = SignalGsm(-51, null, null),
                    connectionStatus = NoneConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                )
            )

            add(
                CellGsm(
                    network = null,
                    cid = 3,
                    lac = 2,
                    bsic = 2,
                    band = null,
                    signal = SignalGsm(-51, null, null),
                    connectionStatus = NoneConnection(),
                    subscriptionId = 0,
                    timestamp = null,
                )
            )
        }

        val result = postprocessor.postprocess(cells)
            .filterIsInstance(CellGsm::class.java)
        result.size shouldBe 4

        result.filter { it.network == Network.map("23001") }.size shouldBe 2
        result.filter { it.network == Network.map("23001") && it.cid == 2 }.size shouldBe 1
        result.filter { it.network == Network.map("23002") }.size shouldBe 1
        result.filter { it.network == null }.size shouldBe 1

        val networks = result.map { it.network }.distinct()
        networks.distinct().size shouldBe 3 // 23001, 23002, null

    }

    fun nr(plmn: String?, pci: Int, arfcn: Int, nci: Long? = null, serving: Boolean = false, sub: Int = 4) = CellNr(
        network = plmn?.let { Network.map(it) },
        nci = nci,
        tac = null,
        pci = pci,
        band = BandTableNr.map(arfcn),
        signal = SignalNr(null, null, null, -100, -11, 8, null),
        connectionStatus = if (serving) PrimaryConnection() else NoneConnection(),
        subscriptionId = sub,
        timestamp = null,
    )

    "NR neighbours on other channels, the only network known from two of them" {
        val result = postprocessor.postprocess(
            listOf(
                nr("23002", pci = 862, arfcn = 362650, nci = 14857355664, serving = true),
                nr("23002", pci = 480, arfcn = 152690, nci = 14857355744),
                nr(null, pci = 687, arfcn = 362650),
                nr(null, pci = 322, arfcn = 152690),
                nr(null, pci = 713, arfcn = 644640),
                nr(null, pci = 100, arfcn = 644640),
                // The other SIM
                nr("23001", pci = 193, arfcn = 635232, serving = true, sub = 2),
                nr(null, pci = 277, arfcn = 154570, sub = 2),
            )
        )

        result.filter { it.subscriptionId == 4 }.map { it.network }.distinct() shouldBe listOf(Network.map("23002"))
        result.filter { it.subscriptionId == 2 }.map { it.network }.distinct() shouldBe listOf(Network.map("23001"))
    }

    "NR neighbours of two networks are told apart by channel" {
        val result = postprocessor.postprocess(
            listOf(
                nr("23002", pci = 1, arfcn = 362650, serving = true),
                nr("23001", pci = 2, arfcn = 154570),
                nr(null, pci = 3, arfcn = 154570),
                nr(null, pci = 4, arfcn = 644640),
            )
        )

        result[2].network shouldBe Network.map("23001")
        result[3].network shouldBe null
    }

})
