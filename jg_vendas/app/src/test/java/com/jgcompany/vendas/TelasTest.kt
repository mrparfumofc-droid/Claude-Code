package com.jgcompany.vendas

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test

/**
 * Fotos das telas no PC, com o código real do app e números de mentira
 * (gera PNG em app/src/test/snapshots/images). Rodar: recordPaparazziDebug.
 */
open class TelasTest {
    open val noite = false

    @get:Rule
    val paparazzi by lazy {
        Movimento.desligado = true
        Paparazzi(
            deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = if (noite) NightMode.NIGHT else NightMode.NOTNIGHT),
            theme = "AppTheme",
            renderingMode = SessionParams.RenderingMode.V_SCROLL,
            maxPercentDifference = 100.0,
            useDeviceResolution = true,
        )
    }

    private val ui by lazy { Ui(paparazzi.context) }
    private val sufixo get() = if (noite) "_noite" else ""

    private val lojas = listOf(
        Loja("ml-jsg", "Mercado Livre - Sr Parfum", "ML Sr Parfum", "ml", true, true, 20),
        Loja("ml-eliab", "Mercado Livre - Eliab", "ML Eliab", "ml", true, true, 20),
        Loja("ml-dudah", "Mercado Livre - Dudah", "ML Dudah", "ml", true, true, 20),
        Loja("ml-joabe", "Mercado Livre - Joabe CPF", "ML Joabe CPF", "ml", true, true, 20),
        Loja("sr", "Brechó Sr Parfum (site)", "Brechó Sr Parfum", "site", true, true, 60),
        Loja("rn", "Royal Niche (site)", "Royal Niche", "site", true, true, 5400),
    )

    private val top = listOf(
        TopItem("Perfume Chanel Bleu de Chanel Parfum 100ml", 9, 12411.10),
        TopItem("Decant Xerjoff Erba Pura (10ml)", 7, 1525.30),
        TopItem("Perfume Amouage Love Hibiscus Edp 100ml", 4, 9991.60),
        TopItem("Creed Absolu Aventus - Eau de Parfum (100ml)", 3, 10718.70),
        TopItem("Decant Louis Vuitton City Of Stars (5ml)", 3, 404.70),
    )

    private fun resumo(vazio: Boolean = false): Resumo {
        val horas = DoubleArray(24)
        if (!vazio) {
            horas[1] = 1792.54; horas[5] = 482.97; horas[8] = 937.9; horas[9] = 2140.0; horas[10] = 1379.9
            horas[11] = 598.0; horas[13] = 3806.57; horas[14] = 1137.63; horas[15] = 642.0
        }
        val ontem = DoubleArray(24) { if (it in 8..22) 300.0 + (it * 137 % 900) else 0.0 }
        val dias = (0 until 30).map {
            Dia(String.format("2026-%02d-%02d", if (it < 17) 11 else 12, if (it < 17) it + 14 else it - 16), 4200.0 + (it * 977 % 9300), 5 + it % 9)
        }
        val hoje = if (vazio) {
            Janela(Soma(0.0, 0), Soma(1840.0, 3), emptyMap(), emptyList())
        } else {
            Janela(
                Soma(12275.51, 13), Soma(10402.0, 11),
                mapOf(
                    "ml-eliab" to Soma(5897.70, 5), "sr" to Soma(3213.44, 4), "rn" to Soma(1789.90, 2),
                    "ml-dudah" to Soma(1374.47, 2),
                ),
                top,
            )
        }
        val d7 = Janela(
            Soma(100637.90, 107), Soma(118420.0, 121),
            mapOf(
                "ml-eliab" to Soma(48510.0, 56), "ml-jsg" to Soma(32446.0, 19), "sr" to Soma(13151.0, 18),
                "rn" to Soma(4962.0, 4), "ml-dudah" to Soma(863.9, 5), "ml-joabe" to Soma(705.0, 5),
            ),
            top,
        )
        return Resumo(
            agora = "2026-12-13T15:32:10", ev = 90, lojas = lojas,
            janelas = mapOf("hoje" to hoje, "ontem" to d7, "d7" to d7, "d15" to d7, "d30" to d7),
            horasHoje = horas, horasOntem = ontem, dias = dias,
            aguardando = Soma(if (vazio) 0.0 else 804.3, if (vazio) 0 else 2),
            ultima = if (vazio) null else Venda(
                "ml-eliab", "ML Eliab", "1", 1379.90, "2026-12-13T15:20:02", "", "",
                "1x Perfume Chanel Bleu L'exclusif Parfum 100ml", "", "Pix", 90
            ),
        )
    }

    private fun painel(janela: String, vazio: Boolean = false): PainelView {
        val p = PainelView(paparazzi.context, ui)
        p.mostrar(resumo(vazio), janela, false)
        p.situacao("Ao vivo · 15:32", R.color.accent, true)
        return p
    }

    @Test
    fun hoje() = paparazzi.snapshot(painel("hoje"), "hoje$sufixo")

    @Test
    fun seteDias() = paparazzi.snapshot(painel("d7"), "sete_dias$sufixo")

    @Test
    fun semVendas() {
        val p = painel("hoje", true)
        p.situacao("Sem conexão · números das 15:32", R.color.warn, false)
        p.faixa(FaixaVersao("Versão 1.6 pronta", "Confirme na tela do Android.", "Instalar", -1, true))
        paparazzi.snapshot(p, "sem_vendas$sufixo")
    }

    @Test
    fun baixando() {
        val p = painel("hoje")
        p.faixa(FaixaVersao("Baixando a versão 1.6", "42%", "", 42, false))
        paparazzi.snapshot(p, "baixando$sufixo")
    }

    @Test
    fun ajustes() {
        val a = AjustesView(paparazzi.context, ui)
        a.mostrar(
            listOf(
                ItemAjuste("Som da venda", "Mostra um aviso de exemplo com o som.", null, "Testar") {},
                ItemAjuste("Avisos", "Ligados.", true, "") {},
                ItemAjuste("Bateria", "Com restrição: de tela apagada o aviso pode atrasar.", false, "Liberar") {},
                ItemAjuste("Volume e vibração", "O som da venda segue o volume de notificações.", null, "Abrir") {},
                ItemAjuste("Versão 1.5", "Você está na mais nova.", true, "Procurar") {},
                ItemAjuste("Código de acesso", "Sair e digitar outro código.", null, "Trocar") {},
            )
        )
        paparazzi.snapshot(a, "ajustes$sufixo")
    }
}

class TelasNoiteTest : TelasTest() {
    override val noite = true
}
