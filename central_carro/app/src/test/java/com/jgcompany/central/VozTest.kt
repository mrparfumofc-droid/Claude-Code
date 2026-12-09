package com.jgcompany.central

import org.junit.Assert.assertEquals
import org.junit.Test

/** O que o assistente entende sem internet. */
class VozTest {
    private fun p(s: String) = VoiceCmd.parse(s)

    @Test fun rota() {
        assertEquals(Cmd.Nav("Shopping Iguatemi"), p("Kia, me leva para o Shopping Iguatemi"))
        assertEquals(Cmd.Nav("casa"), p("me leva pra casa"))
        assertEquals(Cmd.RouteOff, p("cancela a rota"))
        assertEquals(Cmd.RouteOff, p("parar navegação"))
        assertEquals(Cmd.RouteOff, p("tira a rota do mapa"))
    }

    @Test fun musica() {
        assertEquals(Cmd.Next, p("Próxima música"))
        assertEquals(Cmd.Next, p("pula essa"))
        assertEquals(Cmd.Prev, p("volta a música"))
        assertEquals(Cmd.Pause, p("pausa"))
        assertEquals(Cmd.Play, p("toca música"))
        assertEquals(Cmd.PlaySearch("legiao urbana"), p("toca Legião Urbana"))
        assertEquals(Cmd.Open("radio"), p("toca o rádio"))
    }

    @Test fun volumeEAr() {
        assertEquals(Cmd.VolUp, p("aumenta o volume"))
        assertEquals(Cmd.VolDown, p("abaixa o som"))
        assertEquals(Cmd.Climate, p("aumenta o ar"))
        assertEquals(Cmd.Climate, p("liga o ar-condicionado"))
    }

    @Test fun visual() {
        assertEquals(Cmd.Color("Vermelho", Themes.palette.first { it.first == "Vermelho" }.second), p("muda a cor do painel para vermelho"))
        assertEquals(Cmd.Color("Champanhe", Themes.palette.first { it.first == "Champanhe" }.second), p("deixa o painel dourado"))
        assertEquals(Cmd.SetTheme("sorento", "Sorento"), p("muda o tema para Sorento"))
        assertEquals(Cmd.SetTheme("executivo_painel", "Executivo Painel"), p("tema executivo painel"))
        assertEquals(Cmd.EqPreset("Rock"), p("equalizador no modo rock"))
    }

    @Test fun rotaEApps() {
        assertEquals(Cmd.Nav("Shopping Iguatemi"), p("me leva para o Shopping Iguatemi"))
        assertEquals(Cmd.Nav("Ijuí"), p("navegar até Ijuí"))
        assertEquals(Cmd.Open("camera de re"), p("abre a câmera de ré"))
        assertEquals(Cmd.Open("youtube"), p("abrir o YouTube"))
        assertEquals(Cmd.Time, p("que horas são"))
        assertEquals(Cmd.Online("Qual o preço da gasolina hoje?"), p("Qual o preço da gasolina hoje?"))
    }

    /** Frases como o reconhecimento offline devolve depois do "Kia" (testadas no PC com o Vosk). */
    @Test fun depoisDoKia() {
        assertEquals(Cmd.VolDown, p("a baixa o volume"))
        assertEquals(Cmd.Open("radio"), p("abril rádio"))
        assertEquals(Cmd.Next, p("Kia, próxima música"))
        assertEquals(Cmd.VolUp, p("kia aumenta o volume"))
        assertEquals(Cmd.Nav("posto mais perto"), p("me leva para o posto mais perto"))
        assertEquals(Cmd.Time, p("que horas são"))
        assertEquals(Cmd.PlaySearch("legiao urbana"), p("toca legião urbana"))
        assert(p("qual a previsão do tempo amanhã") is Cmd.Online)
    }

    @Test fun brilhoEModo() {
        assertEquals(Cmd.Bright(+25, null), p("aumenta o brilho da tela"))
        assertEquals(Cmd.Bright(-25, null), p("Kia, diminui o brilho"))
        assertEquals(Cmd.Bright(null, 100), p("brilho no máximo"))
        assertEquals(Cmd.Bright(null, 40), p("coloca o brilho em 40"))
        assertEquals(Cmd.Mode(2), p("modo sport"))
        assertEquals(Cmd.Mode(0), p("muda para o modo eco"))
        assert(p("qual a temperatura para os próximos 15 dias") is Cmd.Online)
    }
}
