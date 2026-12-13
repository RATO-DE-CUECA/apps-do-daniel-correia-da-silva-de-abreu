package com.handtracking.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Base64
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Desenha o esqueleto da mão e o menu flutuante, com 4 apps (verde, vermelho, azul e amarelo).
 *  - Formato "Janela" (padrão): uma janela de vidro com os apps em grade (ícone + nome), no estilo
 *    do Apple Vision Pro. Cada janela tem um botão "•••" em cima (opções), e embaixo uma bolinha
 *    (fecha) e uma barrinha (move). As janelas ficam levemente inclinadas na direção de quem olha.
 *    No modo VR Box o fundo das janelas é a câmera desfocada (vidro fosco de verdade).
 *  - Formato "Pulso" (opção na aba "Menu" das configurações; o padrão continua sendo "Janela"): a barra de três
 *    ícones (Ajustes, YouTube e Jogos) aparece ao lado do pulso de uma das mãos, no sentido do antebraço, e anda
 *    junto com ela. A primeira mão que aparece carrega o menu; com a outra mão você encosta e faz pinça nos ícones.
 *    Os menus abertos continuam sendo janelas de vidro (•••, bolinha e barrinha) que abrem na sua frente.
 *  - Encostar o dedo indicador num ícone: ele cresce um pouco e acende.
 *  - Pinça rápida (fechar e abrir os dedos) num ícone: abre (ou fecha) o menu daquele ícone.
 *  - Os ícones ficam sempre no lugar (não dá para arrastar).
 *  - Pinça na barrinha branca embaixo da barra: move a barra inteira.
 *  - Pinça na barrinha branca embaixo de um menu: move só aquele menu.
 *  - Menu vermelho (modo normal): mostra o YouTube; a pinça funciona como o dedo na tela
 *    (pinça rápida = clique, pinça e arrastar = rolar).
 *  - Menu verde: configurações, em duas abas. "Mão": estilo da mão (normal ou Meta Quest).
 *    "Menu": formato da barra (horizontal, em arco ou vertical). As escolhas ficam salvas no aparelho.
 *  - Menu azul ("Jogos"): lista dos jogos (Blocos, Tiro, Física e Robô). A lista também sabe abrir jogos instalados no celular
 *    (APK) pelo nome, se algum for acrescentado em appGameNames.
 *  - Jogo "Tiro" (teste), pela lista de Jogos: abre uma mesa 3D com a pistola deitada em cima. Leve a mão até
 *    a pistola e feche a mão toda em cima dela para pegá-la (um anel amarelo mostra quando a mão está no lugar).
 *    Na mão, a pistola é um modelo 3D que gira junto com ela (a orientação da mão em 3D vem dos pontos x, y e z
 *    do MediaPipe). Abrir a mão solta a pistola: ela cai na mesa, onde a mão estava. Vire a cabeça para ver a
 *    mesa de outros lados. Com a mão fechada ela não conta como pinça. Atirar vem depois.
 *    Modelo: "PSX Firearms Free" de heyheythere, licença CC BY 4.0 (https://heyheythere.itch.io/psx-firearms-free),
 *    convertido para triângulos de cor lisa e guardado em GUN_MODEL (244 triângulos).
 *  - Jogo "Física" (teste), pela lista de Jogos: uma mesa 3D com um quadrado e um disco (círculo). A mão toda
 *    (palma e cada dedo) é um conjunto de pequenos círculos na mesa que EMPURRAM os dois: eles deslizam com atrito,
 *    giram, batem um no outro e quicam nas bordas. Fechar a mão toda em cima de um deles o SEGURA (ele sobe um pouco
 *    e acompanha a mão; girar a mão gira o objeto); abrir a mão solta, e se a mão estava se mexendo ele sai
 *    arremessado. A física fica na classe PhysTable (no fim deste arquivo); os valores de atrito, quique e peso
 *    estão no começo dela e é só mudar os números. Fechar e abrir o menu de novo reinicia.
 *  - Jogo "Robô" (teste), pela lista de Jogos: um robô azul fica parado na sua frente, no mundo (vire a cabeça e ele fica
 *    no lugar). Faça o sinal de paz (✌: indicador e médio esticados) com as DUAS mãos e afaste uma da outra: o robô
 *    se desmonta e as peças (inclusive as de dentro: núcleo, bateria, placa e engrenagem) ficam flutuando. Pegue as
 *    peças com a pinça e leve de um lado para o outro (chegar a mão perto da câmera traz a peça para perto). Para montar
 *    de novo: ✌ nas duas mãos e junte-as de volta. Os números do jogo (ROB_*) ficam no começo do companion object.
 *  - Menu "Chrome" (4º ícone da barra): um navegador no Google, na mesma janela do YouTube (modo normal e VR Box). O
 *    microfone ao lado da barrinha branca faz a pesquisa por voz, igual ao do YouTube, mas busca no Google. Pinça rápida
 *    = clique, pinça e arrastar = rolar. Cada site lembra a última página quando você troca de um para o outro.
 *  - Menu amarelo: mini jogo 3D de empilhar blocos numa mesa. Pinça num bloco: ele sobe e você leva
 *    até onde quer (a marca amarela na mesa mostra onde ele vai cair); solta para cair. Para ver a mesa
 *    de outros lados: vire a cabeça (a mesa "gira" junto) ou faça pinça na mesa e arraste. O botão
 *    redondo no canto reinicia.
 *  - Profundidade: pinça na barrinha branca (da barra ou de um menu) e EMPURRAR a mão para longe da câmera
 *    afasta o menu (ele fica menor); PUXAR a mão para perto aproxima (ele fica maior). Tudo cresce ou encolhe
 *    em volta da barra. No VR Box cada olho vê o menu um pouco deslocado, o que dá a sensação 3D.
 *    O botão "Centralizar" também volta a distância ao normal.
 *  - Mundo virtual (experimental), na aba "Mundo" das configurações: a imagem da câmera some e você fica num lugar
 *    escuro, com um chão quadriculado que some ao longe, e as mãos viram uma mão 3D translúcida com contorno claro
 *    (modelo "Hand (low poly)" de scribbletoad, CC BY 4.0, guardado em HAND_MODEL). A câmera continua ligada por
 *    baixo: é ela que vê as suas mãos (e, sem giroscópio, para onde você vira a cabeça). Os menus funcionam igual.
 * No modo VR Box também desenha a imagem da câmera e repete tudo para os dois olhos.
 *
 * Modo 3D ("mundo"): com a câmera traseira e o giroscópio, a barra e os menus ficam parados
 * no espaço. Se você vira a cabeça, eles saem da tela e ficam no lugar onde você os deixou.
 */
class HandOverlayView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    @Volatile private var result: HandLandmarkerResult? = null
    @Volatile private var imageWidth = 1
    @Volatile private var imageHeight = 1
    @Volatile private var frame: Bitmap? = null

    /** true = tela dividida (VR Box); false = modo normal (só o esqueleto por cima do preview). */
    @Volatile var vrMode: Boolean = false
        set(value) {
            field = value
            postInvalidate()
        }

    private val linePaint = Paint().apply {
        color = Color.WHITE
        strokeWidth = 6f
        isAntiAlias = true
        style = Paint.Style.STROKE
    }
    private val pointPaint = Paint().apply {
        color = Color.rgb(30, 60, 255)
        strokeWidth = 6f
        isAntiAlias = true
        style = Paint.Style.FILL
    }
    private val framePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dividerPaint = Paint().apply {
        color = Color.DKGRAY
        strokeWidth = 4f
    }
    private val frameRect = RectF()

    // ---- Barra de ícones e menus ----
    private val fillPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }
    private val outlinePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.argb(140, 0, 0, 0)
    }
    private val pressRingPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.WHITE
    }
    private val panelBorderPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val pinchPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.YELLOW
    }
    private val rect = RectF()

    private val iconColors = intArrayOf(
        Color.rgb(67, 160, 71),   // verde
        Color.rgb(229, 57, 53),   // vermelho
        Color.rgb(30, 136, 229),  // azul
        Color.rgb(84, 98, 128)    // cinza-azulado (Chrome)
    )

    // Posição do CENTRO da barra, de 0 a 1 (fração da imagem da câmera).
    // Altura: 0 = topo da imagem, 1 = embaixo. (0.55 = meio da tela)
    private var barNX = 0.5f
    private var barNY = 0.55f

    // Menu aberto (índice do ícone) ou NONE. Só um menu fica aberto por vez.
    private var openMenu = NONE

    // Cada menu lembra a própria posição depois que você o move (centro, de 0 a 1).
    // Enquanto não foi movido, ele aparece em cima da barra e acompanha a barra.
    private val panelMoved = BooleanArray(ICON_COUNT)
    private val panelNX = FloatArray(ICON_COUNT)
    private val panelNY = FloatArray(ICON_COUNT)

    // Geometria em pixels da imagem da câmera (recalculada a cada desenho).
    private var sceneReady = false
    private var iconS = 0f
    private var gap = 0f
    private var barW = 0f
    private var barH = 0f
    private var barCX = 0f
    private var barCY = 0f
    private var barLeft = 0f
    private var barTop = 0f
    private var handleCX = 0f
    private var handleCY = 0f
    private var handleW = 0f
    private var handleH = 0f
    private val iconCX = FloatArray(ICON_COUNT)
    private val iconCY = FloatArray(ICON_COUNT)
    // Tamanho dos ícones da barra e espaço entre eles (iguais a iconS e gap, menos no formato "Pulso", que tem ícones menores).
    private var barIconS = 0f
    private var barGap = 0f

    // ---- Menu no pulso (formato "Pulso"): a barra de ícones acompanha o pulso de uma das mãos ----
    private var wristHave = false          // uma mão está carregando o menu (ou sumiu há pouco)
    private var wristVis = 0f              // 0 = escondido, 1 = visível (animação de aparecer e sumir)
    private var wristRawX = 0f             // pulso da mão que carrega o menu, em pixels da imagem (sem suavizar)
    private var wristRawY = 0f
    private var wristSX = 0f               // pulso suavizado
    private var wristSY = 0f
    private var wristDX = 0f               // direção do antebraço (do nó do dedo médio para o pulso), tamanho 1
    private var wristDY = 1f
    private var wristHS = 0f               // tamanho da palma (pixels da imagem, suavizado)
    private var wristSeenAt = 0L           // última vez que a mão do menu foi vista

    private var panelW = 0f
    private var panelH = 0f
    private var panelLeft = 0f
    private var panelTop = 0f
    private var pHandleCX = 0f
    private var pHandleCY = 0f
    private var pHandleW = 0f

    // Estado: 0 = normal, 1 = dedo encostando, 2 = segurado.
    private val iconState = IntArray(ICON_COUNT)
    private val iconTouch = BooleanArray(ICON_COUNT)
    private var handleState = 0
    private var pHandleState = 0

    // Pinça (pegar).
    private var grabbed = NONE
    private var grabOffsetX = 0f
    private var grabOffsetY = 0f
    private var tapCancelled = false   // true = a mão se afastou, então não conta como toque
    private var grabStartTime = 0L
    private var grabStartX = 0f
    private var grabStartY = 0f
    private val pinchX = FloatArray(MAX_HANDS)
    private val pinchY = FloatArray(MAX_HANDS)
    private var pinchCount = 0

    // ---- YouTube dentro do menu vermelho (só no modo normal) ----
    /** Avisa a tela onde o YouTube deve ficar: (visível, x, y, largura, altura, raio), em pixels da view. */
    var onWebPanel: ((Boolean, Float, Float, Float, Float, Float) -> Unit)? = null
    /** Envia a pinça como toque para o YouTube: (ação do MotionEvent, x, y) em pixels do YouTube. */
    var onWebTouch: ((Int, Float, Float) -> Unit)? = null
    private var touchScale = 1f      // pixels da view por pixel da imagem (modo normal)
    private var lastWebPX = 0f       // última posição do toque no YouTube (pixels da imagem)
    private var lastWebPY = 0f
    private var panelCorner = 0f

    // ---- YouTube no modo VR Box (desenhado por nós, uma vez para cada olho) ----
    /** Pede para ligar/desligar o YouTube "virtual" (quem faz isso é a MainActivity). */
    var onVrWebWanted: ((Boolean) -> Unit)? = null
    /** Pinça -> toque no YouTube virtual: (ação, x, y) em pixels do YouTube virtual. */
    var onVrWebTouch: ((Int, Float, Float) -> Unit)? = null
    @Volatile private var webFrame: Bitmap? = null
    private val webSrc = Rect(0, 0, WebTexture.WIDTH, WebTexture.HEIGHT)

    /** Avisa qual site a janela da web deve mostrar quando ela abre ou troca: 0 = YouTube, 1 = Chrome (Google). */
    var onWebSite: ((Int) -> Unit)? = null
    private var notifiedSite = -1

    // ---- Pesquisa por voz (YouTube e Chrome): botão de microfone ao lado da barrinha branca do menu ----
    /** Pinça rápida no microfone: a tela começa a ouvir (ou cancela, se já estiver ouvindo). */
    var onVoiceSearch: (() -> Unit)? = null
    @Volatile private var voiceState = 0     // 0 parado, 1 ouvindo, 2 buscando, 3 aviso
    @Volatile private var voiceText = ""
    private var micOn = false                // o botão de microfone está na tela
    private var micCX = 0f
    private var micCY = 0f
    private var micR = 0f
    private var micTouch = false             // dedo indicador encostando no microfone
    private val micPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** Muda o aviso da pesquisa por voz: 0 some, 1 ouvindo, 2 buscando, 3 aviso (erro). */
    fun setVoiceState(state: Int, text: String) {
        voiceState = state
        voiceText = text
        postInvalidate()
    }

    // ---- Configurações (1º ícone, verde): estilo da mão ----
    private val prefs = context.getSharedPreferences("aether_mr", Context.MODE_PRIVATE)

    /** Estilo da mão: STYLE_NORMAL (linhas e pontos) ou STYLE_QUEST (mão translúcida). Fica salvo. */
    var handStyle: Int = prefs.getInt("hand_style", STYLE_NORMAL)
        set(value) {
            field = value
            prefs.edit().putInt("hand_style", value).apply()
            postInvalidate()
        }

    /** Formato do menu: LAYOUT_GRID (janela), LAYOUT_HORIZONTAL, LAYOUT_ARC (em arco) ou LAYOUT_VERTICAL. Fica salvo. */
    var menuLayout: Int = prefs.getInt("menu_layout", LAYOUT_GRID)
        set(value) {
            field = value
            prefs.edit().putInt("menu_layout", value).apply()
            postInvalidate()
        }

    /** Mundo virtual (experimental): true = troca a imagem da câmera por um lugar escuro com chão quadriculado. Fica salvo. */
    var virtualWorld: Boolean = prefs.getBoolean("virtual_world", false)
        set(value) {
            field = value
            prefs.edit().putBoolean("virtual_world", value).apply()
            onVirtualWorld?.invoke(value)
            postInvalidate()
        }

    /** Avisa a tela (MainActivity) quando o mundo virtual liga ou desliga: no modo normal ela esconde a câmera. */
    var onVirtualWorld: ((Boolean) -> Unit)? = null

    // ---- Tamanho dos menus: pinça no cantinho de baixo à direita e arrastar aumenta ou diminui ----
    // 1 = tamanho padrão. Cada menu lembra o próprio tamanho (fica salvo no aparelho).
    private val panelScale = FloatArray(ICON_COUNT) { prefs.getFloat("panel_scale_$it", 1f).coerceIn(PANEL_SCALE_MIN, PANEL_SCALE_MAX) }
    private var panelBaseW = 0f                     // tamanho padrão do menu aberto (antes de aumentar/diminuir)
    private var panelBaseH = 0f
    private var cornerOn = false                    // o cantinho de redimensionar está na tela
    private var cornerCX = 0f                       // centro do cantinho (para encostar e pegar)
    private var cornerCY = 0f
    private var cornerR = 0f
    private var cornerTouch = false                 // dedo indicador encostando no cantinho
    private var resizeL0 = 0f                       // canto de cima à esquerda do menu (fica parado enquanto você puxa)
    private var resizeT0 = 0f
    private var resizeOffX = 0f                     // diferença entre o canto de baixo à direita e a pinça, ao pegar
    private var resizeOffY = 0f
    private val cornerPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var settingsTab = 0                     // aba aberta nas configurações: 0 = Mão, 1 = Menu, 2 = Mundo
    private val tabL = FloatArray(TAB_COUNT)        // abas (esquerda de cada uma)
    private var tabT = 0f
    private var tabW = 0f
    private var tabH = 0f
    private val tabTouch = BooleanArray(TAB_COUNT)
    private var tabHeld = -1
    private val optL = FloatArray(OPT_MAX)          // cartões de escolha: lado esquerdo de cada um
    private var optT = 0f                           // topo (igual para todos)
    private var optW = 0f
    private var optH = 0f
    private val optTouch = BooleanArray(OPT_MAX)
    private var optHeld = -1
    // ---- Jogo de tiro (teste): pistola de blocos na mão fechada ----
    private val gunOn = BooleanArray(MAX_HANDS)         // mão fechada segurando a pistola
    private val gunCnt = IntArray(MAX_HANDS)            // contador para não piscar (histerese)
    private val gunX = FloatArray(MAX_HANDS)            // centro da palma, em pixels da imagem (suavizado)
    private val gunY = FloatArray(MAX_HANDS)
    private val gunAX = FloatArray(MAX_HANDS)           // para onde aponta o cano (pulso -> nó do dedo médio), em 3D
    private val gunAY = FloatArray(MAX_HANDS)
    private val gunAZ = FloatArray(MAX_HANDS)
    private val gunBX = FloatArray(MAX_HANDS)           // "para cima" da pistola (lado do polegar), em 3D
    private val gunBY = FloatArray(MAX_HANDS)
    private val gunBZ = FloatArray(MAX_HANDS)
    private val gunHS = FloatArray(MAX_HANDS)           // tamanho da palma da mão em pixels (estimado, estável)
    private val gunSa = FloatArray(MAX_HANDS) { 1f }    // cano aponta para longe (+1) ou para a câmera (-1)
    private val gunSb = FloatArray(MAX_HANDS) { 1f }    // lado de cima da pistola vira para longe (+1) ou para a câmera (-1)
    private val gunFa = IntArray(MAX_HANDS)             // quadros seguidos contrariando o sinal do cano
    private val gunFb = IntArray(MAX_HANDS)
    private val gunTmpX = FloatArray(21)
    private val gunTmpY = FloatArray(21)
    private val gunTmpZ = FloatArray(21)
    // Mesa do jogo de tiro: a pistola começa deitada em cima da mesa e você a pega fechando a mão em cima dela.
    private var gunHeld = -1                            // mão que está segurando a pistola (-1 = ela está na mesa)
    private val gunWasOn = BooleanArray(MAX_HANDS)      // a mão estava fechada no quadro anterior?
    private val gunCloseAt = LongArray(MAX_HANDS)       // quando a mão fechou (para pegar quem fecha a mão a caminho da pistola)
    private var gunTX = 0f                              // onde a pistola está na mesa (x e z); gunTY = altura acima do tampo
    private var gunTZ = GUN_HOME_Z
    private var gunTY = 0f
    private var gunTYaw = GUN_TABLE_YAW                 // para onde aponta o cano, girado em torno da vertical
    private var gunHover = false                        // uma mão aberta está em cima da pistola da mesa
    private var gunRadius = 0f                          // tamanho da pistola da mesa na tela (raio, para o "pegar")
    private var shootLastMs = 0L
    private val gunBox = FloatArray(6)                  // caixa do modelo: minX, maxX, minY, maxY, minZ, maxZ
    private val gunTW = FloatArray(GUN_MAX_FACES * 9)   // pontos do modelo no mundo da mesa (x, y, z de cada ponto)
    private val gunRingPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.YELLOW
    }
    // Modelo 3D da pistola: triângulos (3 pontos, normal e cor), montados uma vez; e áreas de trabalho do desenho.
    private var gunFaceCount = 0
    private val gunLV = FloatArray(GUN_MAX_FACES * 9)
    private val gunLN = FloatArray(GUN_MAX_FACES * 3)
    private val gunLC = IntArray(GUN_MAX_FACES)
    private val gunWV = FloatArray(GUN_MAX_FACES * 9)
    private val gunWZ = FloatArray(GUN_MAX_FACES)
    private val gunWS = FloatArray(GUN_MAX_FACES)
    private val gunOrd = IntArray(GUN_MAX_FACES)
    private val gunPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(170, 20, 24, 34)
    }

    // ---- Jogo de física (teste): quadrado e disco numa mesa, empurrados e segurados com a mão toda ----
    private val phys = PhysTable()                         // a física em si (fim deste arquivo)
    private var physInit = false                           // o jogo já foi iniciado nesta abertura do menu?
    private var physLastMs = 0L
    private val physHeld = IntArray(MAX_HANDS) { -1 }      // corpo que cada mão segura (-1 = nenhum)
    private val physWasOn = BooleanArray(MAX_HANDS)        // a mão estava fechada no quadro anterior?
    private val physCloseAt = LongArray(MAX_HANDS)         // quando a mão fechou
    private val physLmX = FloatArray(MAX_HANDS * 21)       // pontos da mão em pixels da imagem (copiados a cada quadro)
    private val physLmY = FloatArray(MAX_HANDS * 21)
    private val physCurX = FloatArray(MAX_HANDS * 21)      // pontos da mão na mesa (x e z), agora
    private val physCurZ = FloatArray(MAX_HANDS * 21)
    private val physPrevX = FloatArray(MAX_HANDS * 21)     // e no quadro anterior (os passos curtos andam entre os dois)
    private val physPrevZ = FloatArray(MAX_HANDS * 21)
    private val physVelX = FloatArray(MAX_HANDS * 21)      // velocidade de cada ponto (mesa por segundo, suavizada)
    private val physVelZ = FloatArray(MAX_HANDS * 21)
    private val physHandOk = BooleanArray(MAX_HANDS)       // a mão está na imagem e dá para levá-la até a mesa
    private val physPalmX = FloatArray(MAX_HANDS)          // centro da palma na mesa
    private val physPalmZ = FloatArray(MAX_HANDS)
    private val physHandAng = FloatArray(MAX_HANDS)        // para onde aponta a mão na mesa (radianos)
    private val physHsT = FloatArray(MAX_HANDS)            // tamanho da mão na mesa (pulso até o nó do médio)
    private val physOffX = FloatArray(2)                   // onde o corpo fica em relação à palma enquanto segurado
    private val physOffZ = FloatArray(2)
    private val physAngOff = FloatArray(2)                 // giro do corpo em relação à mão
    private val physHover = BooleanArray(2)                // uma mão aberta está em cima do corpo (anel amarelo)
    private val physTgtX = FloatArray(21)                  // áreas de trabalho: pontos da mão na mesa (alvo) e cantos do quadrado
    private val physTgtZ = FloatArray(21)
    private val physCX = FloatArray(4)
    private val physCZ = FloatArray(4)

    // ---- Jogo do robô (teste): o robô desmonta quando você faz o sinal de paz (✌) com as DUAS mãos e afasta uma da outra ----
    // Peças (índice: o que é): 0-1 pés, 2-3 pernas, 4 quadril, 5 tronco (trás), 6 tronco (frente), 7 núcleo, 8 bateria,
    // 9 placa, 10 engrenagem, 11 pescoço, 12 cabeça, 13 antena, 14 ponta da antena, 15-16 ombros, 17-18 braços, 19-20 mãos.
    // As peças de dentro (7 a 10) só aparecem quando o robô se abre. Medidas em "unidades do robô" (o robô montado tem
    // ~0,6 de altura) e multiplicadas por ROB_SCALE na cena. Formas: 0 caixa, 1 cilindro em pé, 2 esfera, 3 engrenagem.
    private val robShape = intArrayOf(0, 0, 1, 1, 0, 0, 0, 2, 0, 0, 3, 1, 0, 1, 2, 2, 2, 1, 1, 2, 2)
    private val robW = floatArrayOf(
        0.090f, 0.090f, 0.052f, 0.052f, 0.200f, 0.210f, 0.210f, 0.064f, 0.050f, 0.075f, 0.064f,
        0.044f, 0.170f, 0.016f, 0.032f, 0.072f, 0.072f, 0.048f, 0.048f, 0.060f, 0.060f
    )
    private val robH = floatArrayOf(
        0.036f, 0.036f, 0.105f, 0.105f, 0.050f, 0.180f, 0.180f, 0.064f, 0.090f, 0.080f, 0.064f,
        0.030f, 0.125f, 0.050f, 0.032f, 0.072f, 0.072f, 0.110f, 0.110f, 0.060f, 0.060f
    )
    private val robD = floatArrayOf(
        0.130f, 0.130f, 0.052f, 0.052f, 0.120f, 0.070f, 0.070f, 0.064f, 0.030f, 0.012f, 0.010f,
        0.044f, 0.140f, 0.016f, 0.032f, 0.072f, 0.072f, 0.048f, 0.048f, 0.060f, 0.060f
    )
    private val robColor = intArrayOf(
        Color.rgb(62, 66, 78), Color.rgb(62, 66, 78), Color.rgb(150, 156, 170), Color.rgb(150, 156, 170),
        Color.rgb(54, 58, 70), Color.rgb(30, 144, 240), Color.rgb(30, 144, 240), Color.rgb(64, 224, 240),
        Color.rgb(102, 187, 106), Color.rgb(38, 120, 92), Color.rgb(255, 167, 38), Color.rgb(120, 126, 140),
        Color.rgb(240, 244, 250), Color.rgb(150, 156, 170), Color.rgb(239, 68, 68), Color.rgb(176, 182, 196),
        Color.rgb(176, 182, 196), Color.rgb(170, 184, 214), Color.rgb(170, 184, 214), Color.rgb(82, 88, 100),
        Color.rgb(82, 88, 100)
    )
    // Onde cada peça fica com o robô montado (x, y, z; o chão é y = 0) e desmontado.
    private val robAX = floatArrayOf(
        -0.058f, 0.058f, -0.058f, 0.058f, 0f, 0f, 0f, 0f, -0.045f, 0.030f, 0.040f,
        0f, 0f, 0f, 0f, -0.138f, 0.138f, -0.145f, 0.145f, -0.145f, 0.145f
    )
    private val robAY = floatArrayOf(
        0.018f, 0.018f, 0.0885f, 0.0885f, 0.166f, 0.281f, 0.281f, 0.290f, 0.260f, 0.290f, 0.245f,
        0.386f, 0.4635f, 0.551f, 0.588f, 0.345f, 0.345f, 0.270f, 0.270f, 0.195f, 0.195f
    )
    private val robAZ = floatArrayOf(
        0.012f, 0.012f, 0f, 0f, 0f, -0.035f, 0.035f, 0f, -0.010f, -0.020f, 0.010f,
        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f
    )
    private val robEX = floatArrayOf(
        -0.20f, 0.20f, -0.20f, 0.20f, 0f, 0f, 0f, 0f, -0.065f, 0.072f, 0f,
        0f, 0f, 0f, 0f, -0.27f, 0.27f, -0.31f, 0.31f, -0.34f, 0.34f
    )
    private val robEY = floatArrayOf(
        0.035f, 0.035f, 0.125f, 0.125f, 0.215f, 0.375f, 0.375f, 0.415f, 0.330f, 0.335f, 0.325f,
        0.500f, 0.600f, 0.720f, 0.775f, 0.420f, 0.420f, 0.310f, 0.310f, 0.200f, 0.200f
    )
    private val robEZ = floatArrayOf(
        0.030f, 0.030f, 0f, 0f, 0f, -0.17f, 0.13f, -0.02f, -0.02f, -0.02f, 0f,
        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f
    )
    private var robotInit = false
    private var robotLastMs = 0L
    private val robLmX = FloatArray(MAX_HANDS * 21)          // pontos da mão em pixels da imagem (copiados a cada quadro)
    private val robLmY = FloatArray(MAX_HANDS * 21)
    private val robHandOk = BooleanArray(MAX_HANDS)          // a mão está na imagem neste quadro
    private val robPeace = BooleanArray(MAX_HANDS)           // a mão está fazendo o sinal de paz
    private val robPalmX = FloatArray(MAX_HANDS)             // centro da palma (pixels da imagem)
    private val robPalmY = FloatArray(MAX_HANDS)
    private val robHandS = FloatArray(MAX_HANDS)             // tamanho da mão (pulso até o nó do dedo médio)
    private var robState = 0                                 // 0 = montado, 1 = desmontado
    private var robExp = 0f                                  // quanto está desmontado agora (0 a 1; anda suave)
    private var robActive = false                            // ✌ nas duas mãos, valendo
    private var robBothSince = 0L                            // desde quando as duas mãos fazem ✌ (0 = não fazem)
    private var robLostSince = 0L                            // desde quando o ✌ sumiu (0 = não sumiu)
    private var robRatio = 0f                                // distância entre as mãos, em tamanhos de mão (suavizada)
    private var robStartRatio = 0f                           // a mesma distância quando o ✌ começou a valer
    private var robCloseRatio = 2f                           // de onde as mãos partiram ao desmontar (para montar de volta)
    private var robChangeAt = 0L                             // quando montou/desmontou pela última vez
    private var robHeld = -1                                 // peça que a pinça está segurando (-1 = nenhuma)
    private var robGrabZc = 1f                               // distância da peça até a câmera ao pegar
    private var robGrabSize = 1f                             // tamanho da mão ao pegar
    private var robDepthK = 1f                               // quanto a mão chegou perto ou foi longe desde que pegou
    private var robOffX = 0f                                 // diferença entre o centro da peça e a pinça ao pegar
    private var robOffY = 0f
    private var robOffZ = 0f
    private val robFX = FloatArray(ROB_PARTS)                // onde cada peça fica quando desmontada (mundo da cena)
    private val robFY = FloatArray(ROB_PARTS)
    private val robFZ = FloatArray(ROB_PARTS)
    private val robDX = FloatArray(ROB_PARTS)                // onde cada peça está agora
    private val robDY = FloatArray(ROB_PARTS)
    private val robDZ = FloatArray(ROB_PARTS)
    private val robSX = FloatArray(ROB_PARTS)                // e na tela (x, y e distância até a câmera)
    private val robSY = FloatArray(ROB_PARTS)
    private val robSD = FloatArray(ROB_PARTS)
    private val robOrder = IntArray(ROB_PARTS)
    private val robPX = FloatArray(32)                       // pontos de um polígono na tela (área de trabalho)
    private val robPY = FloatArray(32)
    private val robGearPath = Path()
    private val robLinePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        strokeJoin = Paint.Join.ROUND
    }
    private val robRingPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.rgb(64, 224, 240)
    }
    init {
        buildRobotGear()
    }

    // ---- App "Jogos": abre jogos (APK) que já estão instalados no celular ----
    private val appCtx: Context = context
    // Para pôr um jogo novo: acrescente o nome aqui, true se for do próprio app (e o menu que ele abre) ou false
    // se for um APK instalado no celular (e pedaços do nome dele em appGameKeys).
    private val appGameNames = arrayOf("Blocos", "Tiro", "Física", "Robô", "Humano")        // nome mostrado
    private val appGameBuiltIn = booleanArrayOf(true, true, true, true, true)       // true = jogo do próprio app (abre aqui dentro)
    private val appGameMenu = intArrayOf(GAME_ICON, SHOOT_MENU, PHYS_MENU, ROBOT_MENU, DUMMY_MENU)  // menu que o jogo do app abre
    private val appGameKeys = arrayOf(                                        // jeitos de o nome aparecer no celular (só para APKs)
        emptyArray<String>(),
        emptyArray<String>(),
        emptyArray<String>(),
        emptyArray<String>()
    )
    private val appGameIntent = arrayOfNulls<Intent>(appGameNames.size)       // como abrir (null = não instalado)
    private val tileL = FloatArray(5)
    // O "Humano" é o último da lista e só aparece no mundo virtual.
    private val gameCount: Int get() = if (virtualWorld) appGameNames.size else appGameNames.size - 1
    private var tileT = 0f
    private var tileW = 0f
    private var tileH = 0f
    private val tileTouch = BooleanArray(5)
    private var tileHeld = -1

    // ---- Janelas de vidro: ••• em cima, bolinha e barrinha embaixo, inclinação e vidro fosco ----
    private var imgW = 0f                           // tamanho da imagem da câmera (para inclinar e desfocar)
    private var imgH = 0f
    private var blurBmp: Bitmap? = null             // câmera bem desfocada (só no modo VR Box)
    private val glassPath = Path()
    private val tiltSrc = FloatArray(8)
    private val tiltDst = FloatArray(8)
    private val tiltMatrix = Matrix()
    private val pillCX = FloatArray(2)              // botão •••: 0 = da janela inicial, 1 = do menu aberto
    private val pillCY = FloatArray(2)
    private var pillW = 0f
    private var pillH = 0f
    private val pillTouch = BooleanArray(2)
    private var pillHeld = -1
    private var dotCX = 0f                          // bolinha que fecha o menu aberto
    private var dotCY = 0f
    private var dotR = 0f
    private var dotTouch = false
    private var popFor = -1                         // lista do •••: -1 = fechada, 0 = da janela inicial, 1 = do menu
    private var popL = 0f
    private var popT = 0f
    private var popW = 0f
    private var popRowH = 0f
    private val popTouch = BooleanArray(2)
    private var popHeld = -1
    private val thinPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setShadowLayer(3f, 0f, 1.5f, Color.argb(120, 0, 0, 0))
    }

    // ---- Visual de vidro e animações da barra ----
    private var barInit = false
    private var arcCX = 0f                          // barra em arco: centro e raio do círculo, ângulos em graus
    private var arcCY = 0f
    private var arcR = 0f
    private val iconScale = FloatArray(ICON_COUNT) { 1f }   // tamanho atual de cada ícone (cresce ao encostar)
    private val iconGlow = FloatArray(ICON_COUNT)           // brilho em volta do ícone (0 a 1)
    private val iconDot = FloatArray(ICON_COUNT)            // bolinha de "menu aberto" (0 a 1)
    private var shownMenu = NONE                    // menu que está na tela (fica enquanto fecha)
    private var panelAnim = 0f                      // 0 = fechado, 1 = aberto (animação suave)
    private var animLastMs = 0L
    private var animating = false
    private val glyphPath = Path()
    private val glassRingPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.argb(140, 255, 255, 255)
    }
    private val bandPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val lmX = FloatArray(21)                // pontos da mão em pixels da tela (para desenhar)
    private val lmY = FloatArray(21)
    private val questPaint = Paint().apply {
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val palmPath = Path()

    // ---- Mini jogo 3D: empilhar blocos numa mesa que você olha de vários lados (4º ícone, amarelo) ----
    // Eixos da cena: x = direita, y = cima, z = em direção a quem olha (na posição inicial da câmera).
    // A mesa vai de -0,5 a 0,5 em x e em z, e o tampo da mesa é y = 0.
    private val gCX = FloatArray(GAME_BLOCKS)        // centro do bloco em x
    private val gCZ = FloatArray(GAME_BLOCKS)        // centro do bloco em z
    private val gBY = FloatArray(GAME_BLOCKS)        // altura da base do bloco (0 = em cima da mesa)
    private val gSX = floatArrayOf(0.26f, 0.22f, 0.19f, 0.24f, 0.17f)   // largura de cada bloco (x)
    private val gSZ = floatArrayOf(0.22f, 0.26f, 0.20f, 0.17f, 0.24f)   // profundidade de cada bloco (z)
    private val gVX = FloatArray(GAME_BLOCKS)
    private val gVZ = FloatArray(GAME_BLOCKS)
    private val gVY = FloatArray(GAME_BLOCKS)        // velocidade de queda (para baixo)
    private val gSupport = IntArray(GAME_BLOCKS)     // em cima de quem (-1 = mesa, -2 = no ar)
    private val gLevel = IntArray(GAME_BLOCKS)       // andar na torre (0 = fora da torre)
    private val gOrder = IntArray(GAME_BLOCKS)
    private val gDraw = IntArray(GAME_BLOCKS)
    private val gTouch = BooleanArray(GAME_BLOCKS)   // dedo indicador encostando no bloco
    private val gColors = intArrayOf(
        Color.rgb(239, 83, 80),
        Color.rgb(255, 202, 40),
        Color.rgb(66, 165, 245),
        Color.rgb(171, 71, 188),
        Color.rgb(102, 187, 106)
    )
    // Retângulo de cada bloco na tela (para pegar com a pinça) e a distância dele até a câmera.
    private val gMinX = FloatArray(GAME_BLOCKS)
    private val gMinY = FloatArray(GAME_BLOCKS)
    private val gMaxX = FloatArray(GAME_BLOCKS)
    private val gMaxY = FloatArray(GAME_BLOCKS)
    private val gDepth = FloatArray(GAME_BLOCKS)
    private var gameHeld = -1
    private var holdDX = 0f
    private var holdDZ = 0f
    private var gameReady = false
    private var gameLastMs = 0L
    private var gameTower = 0
    private var gameBest = 0
    private var lastGameX = 0f
    private var lastGameY = 0f
    private var orbitStartYaw = 0f
    private var orbitStartElev = 0f

    // Câmera do jogo: gira em volta da mesa. O lado de onde você olha vem da cabeça + do arrastar.
    private var camYawManual = GAME_YAW0
    private var camElevManual = GAME_ELEV0
    private var camYaw = 0f             // para onde você olha (giro para a direita, radianos); vem da cabeça, se houver giroscópio
    private var camElev = FP_PITCH0     // quanto você olha para baixo (radianos)
    private var headRefReady = false
    private var headYawAcc = 0f
    private var headYawLast = 0f
    private var headPitch0 = 0f
    private val camE = FloatArray(3)    // posição da câmera
    private val camF = FloatArray(3)    // para frente
    private val camR = FloatArray(3)    // para a direita
    private val camU = FloatArray(3)    // para cima
    private var vpCX = 0f
    private var vpCY = 0f
    private var vpF = 1f
    private val tmp3 = FloatArray(3)
    private val hit2 = FloatArray(2)
    private val sp = FloatArray(2)
    private val pq = FloatArray(8)
    private val facePath = Path()
    private val gridPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(50, 255, 255, 255)
    }
    private val tblLegD = FloatArray(4)           // mesa: distância de cada perna até a câmera (para desenhar de trás para frente)
    private val tblLegO = IntArray(4)
    private val tblSeamPaint = Paint().apply {      // emenda entre as tábuas do tampo
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
        color = Color.argb(110, 80, 52, 28)
    }
    private val tblGrainPaint = Paint().apply {     // veio da madeira
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = 1.2f
        color = Color.argb(42, 90, 60, 30)
    }

    private var backCX = 0f              // botão de voltar (jogos de mesa), no canto de cima à esquerda
    private var backCY = 0f
    private var backR = 0f
    private var backTouch = false
    private var resetCX = 0f
    private var resetCY = 0f
    private var resetR = 0f
    private var resetTouch = false
    private val textPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        isFakeBoldText = true
    }
    private val arrowPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        color = Color.rgb(40, 40, 40)
    }
    private val arrowPath = Path()

    // ---- Profundidade: afastar/aproximar o menu (pinça na barrinha + empurrar/puxar a mão) ----
    // depthZ = distância do menu (1 = normal, menor = mais perto e maior, maior = mais longe e menor).
    // Tudo (barra + menus abertos) cresce ou encolhe em volta do centro da barra.
    private var depthZ = 1f
    private var depthTarget = 1f
    private var depthSettling = false
    private var depthGrabZ = 1f
    private var depthGrabSize = 0f
    private var depthSmoothRatio = 1f
    private var depthShowUntil = 0L
    private var dScale = 1f                       // 1 / effZ: escala do menu na tela
    // Andar de verdade: metros andados para a frente (positivo) vindos da câmera; o menu chega mais perto.
    @Volatile private var walkTarget = 0f
    private var walkSmooth = 0f
    private var walkShown = 0f
    private var effZ = 1f                         // distância final do menu = depthZ - o quanto você andou
    private var pvX = 0f                          // centro da escala (centro da barra, preso à imagem)
    private var pvY = 0f
    private val pinchSX = FloatArray(MAX_HANDS)   // pinça na tela (sem a escala do menu)
    private val pinchSY = FloatArray(MAX_HANDS)
    private val pinchSize = FloatArray(MAX_HANDS) // tamanho da mão que faz a pinça (palma, em pixels)
    private val depthPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        setShadowLayer(4f, 0f, 2f, Color.argb(150, 0, 0, 0))
    }

    /** Calcula a escala do menu e o centro dela (centro da barra, limitado à imagem). */
    private fun updateDepthPivot(iw: Float, ih: Float) {
        effZ = if (worldActive) (depthZ - walkSmooth).coerceIn(WALK_MIN_Z, WALK_MAX_Z) else depthZ
        dScale = 1f / effZ
        if (menuLayout == LAYOUT_WRIST) {
            // Menu no pulso: a barra anda com a mão, então as janelas crescem e encolhem em volta do centro da imagem.
            pvX = iw / 2f
            pvY = ih / 2f
        } else {
            pvX = barCX.coerceIn(0f, iw)
            pvY = barCY.coerceIn(0f, ih)
        }
    }
    /** Ponto da tela -> ponto do "espaço do menu" (onde ficam os ícones e as janelas). */
    private fun layoutX(sx: Float): Float = pvX + (sx - pvX) / dScale
    private fun layoutY(sy: Float): Float = pvY + (sy - pvY) / dScale
    /** Ponto do "espaço do menu" -> ponto na tela. */
    private fun screenX(lx: Float): Float = pvX + (lx - pvX) * dScale
    private fun screenY(ly: Float): Float = pvY + (ly - pvY) * dScale

    /** Empurrar a mão (palma menor) afasta o menu; puxar (palma maior) aproxima. */
    private fun updateDepthFromHand(size: Float) {
        if (depthGrabSize <= 1f || size <= 1f) return
        depthSmoothRatio += (size / depthGrabSize - depthSmoothRatio) * DEPTH_HAND_SMOOTH
        val l = ln(depthSmoothRatio)
        val l2 = if (abs(l) < DEPTH_DEAD) 0f else l - DEPTH_DEAD * sign(l)
        depthTarget = (depthGrabZ * exp(-l2 * DEPTH_GAIN)).coerceIn(DEPTH_MIN_Z, DEPTH_MAX_Z)
        depthShowUntil = SystemClock.uptimeMillis() + DEPTH_LABEL_MS
    }

    // ---- Modo 3D ("mundo"): a barra e os menus ficam parados no espaço, usando o giroscópio ----
    /** true = usa o giroscópio (só com a câmera traseira). false = tudo preso na tela, como antes. */
    @Volatile var worldMode: Boolean = false
        set(value) {
            field = value
            anchorsPending = true
            panelMoved.fill(false)
            postInvalidate()
        }
    @Volatile private var liveRot: FloatArray? = null    // giroscópio mais recente (dispositivo -> mundo)
    @Volatile private var frameRot: FloatArray? = null   // giroscópio na hora do frame (VR Box)
    private var rot: FloatArray? = null                  // matriz usada no desenho atual
    private var worldActive = false
    private var anchorsPending = true                    // precisa (re)posicionar a barra à frente
    private val eRight = floatArrayOf(1f, 0f, 0f)        // direita da tela, nos eixos do aparelho
    private val eUp = floatArrayOf(0f, 1f, 0f)           // cima da tela, nos eixos do aparelho
    private val barDir = FloatArray(3)                   // direção da barra no mundo
    private val panelDir = Array(ICON_COUNT) { FloatArray(3) }  // direção de cada menu no mundo
    private val tmp2 = FloatArray(2)

    fun setResults(newResult: HandLandmarkerResult?, width: Int, height: Int) {
        result = newResult
        imageWidth = width
        imageHeight = height
        postInvalidate()
    }

    /** Usado só no modo VR Box: último frame da câmera (já girado/espelhado) e o giroscópio daquela hora. */
    fun setFrame(bitmap: Bitmap, rotation: FloatArray? = null) {
        frame = bitmap
        frameRot = rotation
        postInvalidate()
    }

    /** Último quadro do YouTube virtual (modo VR Box). */
    fun setWebFrame(bitmap: Bitmap?) {
        webFrame = bitmap
        postInvalidate()
    }

    /** Giroscópio: matriz 3x3 (dispositivo -> mundo), vinda do SensorManager. */
    fun setGyro(matrix: FloatArray) {
        liveRot = matrix
        if (worldMode && !vrMode) postInvalidate()
    }

    fun currentRotation(): FloatArray? = liveRot

    /**
     * Retângulos das mãos na última detecção: (minX, minY, maxX, maxY) de 0 a 1, um para cada mão.
     * O rastreador por câmera usa isso para ignorar as mãos (elas se mexem sozinhas).
     */
    fun handBoxes(): FloatArray? {
        val res = result ?: return null
        val hands = res.landmarks()
        if (hands.isEmpty()) return null
        val out = FloatArray(hands.size * 4)
        for ((i, hand) in hands.withIndex()) {
            var minX = 1f
            var minY = 1f
            var maxX = 0f
            var maxY = 0f
            for (p in hand) {
                minX = min(minX, p.x())
                minY = min(minY, p.y())
                maxX = max(maxX, p.x())
                maxY = max(maxY, p.y())
            }
            out[i * 4] = minX
            out[i * 4 + 1] = minY
            out[i * 4 + 2] = maxX
            out[i * 4 + 3] = maxY
        }
        return out
    }

    /** Rotação da tela (Surface.ROTATION_*): diz onde ficam a direita e o cima da tela no aparelho. */
    fun setDisplayRotation(rotation: Int) {
        when (rotation) {
            Surface.ROTATION_90 -> setAxes(0f, 1f, 0f, -1f, 0f, 0f)
            Surface.ROTATION_180 -> setAxes(-1f, 0f, 0f, 0f, -1f, 0f)
            Surface.ROTATION_270 -> setAxes(0f, -1f, 0f, 1f, 0f, 0f)
            else -> setAxes(1f, 0f, 0f, 0f, 1f, 0f)
        }
        postInvalidate()
    }

    private fun setAxes(rx: Float, ry: Float, rz: Float, ux: Float, uy: Float, uz: Float) {
        eRight[0] = rx; eRight[1] = ry; eRight[2] = rz
        eUp[0] = ux; eUp[1] = uy; eUp[2] = uz
    }

    /** Quanto você andou para a frente (metros, negativo = para trás). Vem do rastreador por câmera. */
    fun setWalk(meters: Float) {
        walkTarget = meters
    }

    /** Traz a barra de volta para a frente de você (e os menus voltam a acompanhar a barra). */
    fun recenter() {
        anchorsPending = true
        depthTarget = 1f
        postInvalidate()
    }

    // Distância focal da câmera, em pixels da imagem (supõe ~66 graus no lado maior).
    private fun focal(iw: Float, ih: Float): Float = max(iw, ih) / 2f / TAN_HALF_FOV

    /** Direção do mundo -> ponto na imagem. Devolve false se estiver atrás da câmera. */
    private fun project(dir: FloatArray, iw: Float, ih: Float, out: FloatArray): Boolean {
        val r = rot ?: return false
        // Direção nos eixos do aparelho (R transposta vezes a direção).
        val dx = r[0] * dir[0] + r[3] * dir[1] + r[6] * dir[2]
        val dy = r[1] * dir[0] + r[4] * dir[1] + r[7] * dir[2]
        val dz = r[2] * dir[0] + r[5] * dir[1] + r[8] * dir[2]
        val fwd = -dz   // a câmera traseira olha para -Z
        if (fwd < 0.05f) return false
        val right = dx * eRight[0] + dy * eRight[1] + dz * eRight[2]
        val up = dx * eUp[0] + dy * eUp[1] + dz * eUp[2]
        val f = focal(iw, ih)
        out[0] = (iw / 2f + f * right / fwd).coerceIn(-OFFSCREEN, OFFSCREEN)
        out[1] = (ih / 2f - f * up / fwd).coerceIn(-OFFSCREEN, OFFSCREEN)
        return true
    }

    /** Ponto na imagem -> direção do mundo. */
    private fun unproject(x: Float, y: Float, iw: Float, ih: Float, out: FloatArray) {
        val r = rot ?: return
        val f = focal(iw, ih)
        val a = (x - iw / 2f) / f
        val b = -(y - ih / 2f) / f
        val vx = a * eRight[0] + b * eUp[0]
        val vy = a * eRight[1] + b * eUp[1]
        val vz = a * eRight[2] + b * eUp[2] - 1f
        val wx = r[0] * vx + r[1] * vy + r[2] * vz
        val wy = r[3] * vx + r[4] * vy + r[5] * vz
        val wz = r[6] * vx + r[7] * vy + r[8] * vz
        val n = sqrt(wx * wx + wy * wy + wz * wz)
        if (n < 1e-6f) return
        out[0] = wx / n
        out[1] = wy / n
        out[2] = wz / n
    }

    fun clear() {
        result = null
        frame = null
        grabbed = NONE
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val bmp = if (vrMode) frame else null
        val iw = (bmp?.width ?: imageWidth).toFloat()
        val ih = (bmp?.height ?: imageHeight).toFloat()
        touchScale = min(width / iw, height / ih)
        imgW = iw
        imgH = ih
        blurBmp = if (bmp != null && !virtualWorld) makeBlur(bmp) else null
        // No VR Box usa o giroscópio da hora do frame (a imagem e o menu ficam combinados).
        rot = if (vrMode) (frameRot ?: liveRot) else liveRot
        // Com o jogo aberto, a barra e o menu ficam presos à tela (a mesa gira com a cabeça, eles não).
        worldActive = worldMode && rot != null && !isTableOpen()
        updateScene(iw, ih)
        updateDepthPivot(iw, ih)
        if (virtualWorld && sceneReady) {
            // Mundo virtual: câmera do chão e mãos 3D, calculadas uma vez para os dois olhos.
            prepareVirtualWorld(iw, ih)
            prepareVirtualHands(iw, ih)
            if (openMenu == DUMMY_MENU) stepDummy(iw, ih) else duInit = false
        } else {
            vhCount = 0
        }

        if (vrMode) {
            val half = width / 2f
            drawRegion(canvas, 0f, half, height.toFloat(), bmp, iw, ih, 1f)     // olho esquerdo
            drawRegion(canvas, half, half, height.toFloat(), bmp, iw, ih, -1f)   // olho direito
            canvas.drawLine(half, 0f, half, height.toFloat(), dividerPaint)
        } else {
            drawRegion(canvas, 0f, width.toFloat(), height.toFloat(), null, iw, ih)
        }

        notifyWebPanel(iw, ih)

        // O jogo precisa redesenhar sempre (os blocos caem sozinhos).
        if (isGameOpen() || animating || openMenu == SHOOT_MENU || openMenu == PHYS_MENU || openMenu == ROBOT_MENU || openMenu == DUMMY_MENU || depthSettling ||
            SystemClock.uptimeMillis() < depthShowUntil
        ) postInvalidateOnAnimation()
    }

    /** O menu verde é o das configurações. */
    private fun isSettingsOpen(): Boolean = openMenu == SETTINGS_ICON

    /** O menu amarelo é o jogo de empilhar blocos. */
    private fun isGameOpen(): Boolean = openMenu == GAME_ICON

    /** Menus que mostram uma mesa 3D: o jogo de blocos, o de tiro e o de física. */
    private fun isTableMenu(m: Int): Boolean = m == GAME_ICON || m == SHOOT_MENU || m == PHYS_MENU || m == ROBOT_MENU || m == DUMMY_MENU

    /** Um jogo de mesa está aberto: a mesa aparece na frente de você, sem janela, e a barra de ícones some. */
    private fun isTableOpen(): Boolean = isTableMenu(openMenu)

    /** Tamanho de referência dos textos dos jogos (a "janela" agora é a tela toda). */
    private fun hudW(): Float = min(imgW, imgH) * 0.68f
    private fun hudX(): Float = backCX + backR * 1.8f
    private fun hudY1(): Float = backCY + hudW() * 0.02f
    private fun hudY2(): Float = hudY1() + hudW() * 0.058f

    /** Os menus do YouTube (vermelho) e do Chrome mostram uma página da web (nos dois modos). */
    private fun isWebMenu(m: Int): Boolean = m == YOUTUBE_ICON || m == CHROME_ICON

    private fun isWebOpen(): Boolean = isWebMenu(openMenu)

    /** Modo normal: o YouTube é uma tela de verdade (WebView) por cima da imagem. */
    private fun isWebPanel(): Boolean = !vrMode && isWebOpen()

    /** Modo VR Box: o YouTube é desenhado por nós, uma vez para cada olho. */
    private fun isVrWeb(): Boolean = vrMode && isWebOpen()

    /** Manda a pinça como toque para o YouTube (o de verdade ou o virtual do VR Box). */
    private fun emitWebTouch(action: Int, px: Float, py: Float) {
        if (vrMode) {
            onVrWebTouch?.invoke(
                action,
                (px - panelLeft) / panelW * WebTexture.WIDTH,
                (py - panelTop) / panelH * WebTexture.HEIGHT
            )
        } else {
            onWebTouch?.invoke(action, (px - panelLeft) * touchScale * dScale, (py - panelTop) * touchScale * dScale)
        }
    }

    /** Diz para a tela onde colocar (ou esconder) o YouTube. */
    private fun notifyWebPanel(iw: Float, ih: Float) {
        if (sceneReady && isWebOpen()) {
            // Antes de mostrar a janela, diz qual site ela deve abrir (e de novo se você troca de um para o outro).
            val site = if (openMenu == CHROME_ICON) SITE_CHROME else SITE_YOUTUBE
            if (site != notifiedSite) {
                notifiedSite = site
                onWebSite?.invoke(site)
            }
        }
        onVrWebWanted?.invoke(sceneReady && isVrWeb())
        val cb = onWebPanel ?: return
        if (!sceneReady || !isWebPanel()) {
            cb(false, 0f, 0f, 0f, 0f, 0f)
            return
        }
        val scale = min(width / iw, height / ih)
        val offsetX = (width - iw * scale) / 2f
        val offsetY = (height - ih * scale) / 2f
        val ds = dScale
        cb(
            true,
            offsetX + screenX(panelLeft) * scale,
            offsetY + screenY(panelTop) * scale,
            panelW * ds * scale,
            panelH * ds * scale,
            panelCorner * ds * scale
        )
    }

    /** Converte as posições (0 a 1) em pixels da imagem e calcula o tamanho de cada peça. */
    private fun applyGeometry(iw: Float, ih: Float) {
        val u = min(iw, ih)
        iconS = u * 0.13f
        gap = iconS * 0.25f
        barIconS = iconS
        barGap = gap
        if (menuLayout == LAYOUT_GRID) {
            val rows = (ICON_SHOWN + 1) / 2
            barW = 2f * (iconS + gap * 2f) + 2f * gap * 1.3f
            barH = iconS * 0.45f + gap * 0.6f + rows * (iconS + iconS * 0.34f + gap * 0.8f) + gap
        } else if (menuLayout == LAYOUT_VERTICAL) {
            barW = iconS + 2f * gap
            barH = ICON_SHOWN * iconS + (ICON_SHOWN + 1) * gap
        } else {
            barW = ICON_SHOWN * iconS + (ICON_SHOWN + 1) * gap
            barH = iconS + 2f * gap
        }
        if (worldActive) {
            if (project(barDir, iw, ih, tmp2)) {
                barCX = tmp2[0]
                barCY = tmp2[1]
            } else {
                barCX = -OFFSCREEN   // atrás de você: fora da tela
                barCY = -OFFSCREEN
            }
        } else {
            barCX = barNX * iw
            barCY = barNY * ih
        }
        val homeX = barCX      // lugar "de casa" das janelas (no formato Pulso a barra anda com a mão, a janela não)
        val homeY = barCY
        barLeft = barCX - barW / 2f
        barTop = barCY - barH / 2f

        when (menuLayout) {
            LAYOUT_GRID -> {
                // Apps em grade de 2 colunas: ícone em cima, nome embaixo.
                val cellW = iconS + gap * 2f
                val cellH = iconS + iconS * 0.34f + gap * 0.8f
                val padTop = iconS * 0.45f + gap * 0.6f
                for (i in 0 until ICON_SHOWN) {
                    iconCX[i] = barLeft + gap * 1.3f + cellW * ((i % 2) + 0.5f)
                    iconCY[i] = barTop + padTop + cellH * (i / 2) + iconS / 2f + gap * 0.1f
                }
            }
            LAYOUT_VERTICAL -> {
                for (i in 0 until ICON_SHOWN) {
                    iconCX[i] = barCX
                    iconCY[i] = barTop + gap + iconS / 2f + i * (iconS + gap)
                }
            }
            LAYOUT_ARC -> {
                // Ícones numa curva (como um arco-íris). O centro da barra fica no meio da curva.
                arcR = iconS * 2.4f
                val spread = ARC_SPREAD * PI_F / 180f
                var cosSum = 0f
                for (i in 0 until ICON_SHOWN) {
                    val a = -spread + i * (2f * spread / (ICON_SHOWN - 1))
                    cosSum += cos(a)
                }
                val cbar = cosSum / ICON_SHOWN
                var minX = Float.MAX_VALUE
                var maxX = -Float.MAX_VALUE
                var minY = Float.MAX_VALUE
                var maxY = -Float.MAX_VALUE
                for (i in 0 until ICON_SHOWN) {
                    val a = -spread + i * (2f * spread / (ICON_SHOWN - 1))
                    iconCX[i] = barCX + arcR * sin(a)
                    iconCY[i] = barCY - arcR * (cos(a) - cbar)
                    minX = min(minX, iconCX[i])
                    maxX = max(maxX, iconCX[i])
                    minY = min(minY, iconCY[i])
                    maxY = max(maxY, iconCY[i])
                }
                arcCX = barCX
                arcCY = barCY + arcR * cbar
                barLeft = minX - iconS / 2f - gap
                barTop = minY - iconS / 2f - gap
                barW = maxX - minX + iconS + 2f * gap
                barH = maxY - minY + iconS + 2f * gap
            }
            else -> {
                for (i in 0 until ICON_SHOWN) {
                    iconCX[i] = barLeft + gap + iconS / 2f + i * (iconS + gap)
                    iconCY[i] = barCY
                }
            }
        }

        handleW = if (menuLayout == LAYOUT_GRID) max(barW * 0.34f, iconS * 1.1f) else max(barW * 0.6f, iconS * 1.1f)
        handleCX = barLeft + barW / 2f
        handleCY = barTop + barH + (if (menuLayout == LAYOUT_GRID) gap * 1.5f else gap * 1.2f)
        pillW = iconS * 0.95f
        pillH = gap * 1.5f
        pillCX[0] = barLeft + barW / 2f
        pillCY[0] = barTop - gap * 1.4f

        if (menuLayout == LAYOUT_WRIST) {
            // Menu no pulso: três ícones pequenos ao lado do pulso, no sentido do antebraço. O tamanho na tela é sempre
            // o mesmo (a escala das janelas não mexe nele); sem barrinha e sem •••.
            updateDepthPivot(iw, ih)
            val k = 1f / dScale
            val sIcon = (wristHS * 0.62f).coerceIn(u * 0.085f, u * 0.13f)
            val sGap = sIcon * 0.24f
            val sw = ICON_SHOWN * sIcon + (ICON_SHOWN + 1) * sGap
            val sh = sIcon + 2f * sGap
            val ext = abs(wristDX) * sw / 2f + abs(wristDY) * sh / 2f
            val dist = wristHS * 0.5f + ext + sGap
            val mg = u * 0.02f
            val loX = sw / 2f + mg
            val loY = sh / 2f + mg
            val sx = (wristSX + wristDX * dist).coerceIn(loX, max(loX, iw - sw / 2f - mg))
            val sy = (wristSY + wristDY * dist).coerceIn(loY, max(loY, ih - sh / 2f - mg))
            barIconS = sIcon * k
            barGap = sGap * k
            barW = sw * k
            barH = sh * k
            barCX = layoutX(sx)
            barCY = layoutY(sy)
            barLeft = barCX - barW / 2f
            barTop = barCY - barH / 2f
            val shown = wristVis >= 0.35f
            for (i in 0 until ICON_SHOWN) {
                iconCX[i] = if (shown) barLeft + barGap + barIconS / 2f + i * (barIconS + barGap) else -OFFSCREEN
                iconCY[i] = if (shown) barCY else -OFFSCREEN
            }
            handleCX = -OFFSCREEN
            handleCY = -OFFSCREEN
            pillCX[0] = -OFFSCREEN
            pillCY[0] = -OFFSCREEN
        }

        // Menu aberto.
        val margin = u * 0.03f
        if (isWebPanel()) {
            // Menu do YouTube (modo normal): maior, para caber a página.
            panelW = iw * 0.92f
            panelH = ih * 0.36f
        } else if (isVrWeb()) {
            // YouTube no VR Box: janela no formato do vídeo (16:9), do tamanho que couber acima da barra.
            val aspect = WebTexture.HEIGHT.toFloat() / WebTexture.WIDTH
            val room = if (isSideLayout()) u * 0.45f else barTop - gap * 3.2f - margin
            panelH = min(u * 0.45f, max(room, u * 0.2f))
            panelW = min(panelH / aspect, iw * 0.9f)
            panelH = panelW * aspect
        } else if (isTableOpen()) {
            // Jogo: janela mais alta; o tamanho dos blocos é sempre proporcional à largura.
            panelW = min(u * (if (menuLayout == LAYOUT_ARC) 0.60f else 0.68f), iw * 0.9f)
            panelH = panelW * GAME_ASPECT
        } else {
            panelW = min(u * 0.62f, iw * 0.9f)
            panelH = u * 0.30f
        }
        if (isSideLayout() && menuLayout != LAYOUT_WRIST && !worldActive) {
            // Barra vertical ou janela: o menu abre ao lado dela, então só pode usar o espaço que sobra.
            val availW = max(iw - margin - (barLeft + barW + gap * 2f), u * 0.3f)
            if (panelW > availW) {
                if (!isWebPanel()) panelH *= availW / panelW
                panelW = availW
            }
        }
        // Tamanho que você escolheu puxando o cantinho (só nos menus em janela; os jogos de mesa ocupam a tela toda).
        panelBaseW = panelW
        panelBaseH = panelH
        if (openMenu != NONE && !isTableOpen()) {
            var ps = panelScale[openMenu]
            if (ps > 1f && !worldActive) {
                // Sem o 3D, o menu maior continua cabendo na tela.
                val fit = min((iw - margin * 2f) / panelW, (ih - margin * 2f - gap * 3.5f) / panelH)
                ps = max(1f, min(ps, fit))
            }
            panelW *= ps
            panelH *= ps
        }
        panelCorner = gap * 1.6f
        pHandleW = panelW * 0.5f
        cornerOn = false
        micOn = false
        val m = openMenu
        if (m != NONE) {
            val left: Float
            val top: Float
            if (panelMoved[m]) {
                if (worldActive) {
                    if (project(panelDir[m], iw, ih, tmp2)) {
                        left = tmp2[0] - panelW / 2f
                        top = tmp2[1] - panelH / 2f
                    } else {
                        left = -OFFSCREEN
                        top = -OFFSCREEN
                    }
                } else {
                    left = panelNX[m] * iw - panelW / 2f
                    top = panelNY[m] * ih - panelH / 2f
                }
            } else if (menuLayout == LAYOUT_WRIST) {
                // Menu no pulso: a janela abre na frente de você (a barra anda com a mão, a janela não).
                left = homeX - panelW / 2f
                top = homeY - panelH / 2f
            } else {
                // Padrão: em cima da barra (ou embaixo dela, se não couber em cima).
                if (isSideLayout()) {
                    // Ao lado da barra: à direita se couber, senão à esquerda.
                    val rightLeft = barLeft + barW + gap * 2f
                    left = if (worldActive || rightLeft + panelW <= iw - margin) rightLeft else barLeft - gap * 2f - panelW
                    top = barCY - panelH / 2f
                } else {
                    left = barCX - panelW / 2f
                    val aboveTop = barTop - gap * 3.2f - panelH
                    top = if (worldActive || aboveTop >= margin) aboveTop else handleCY + gap * 2.2f
                }
            }
            if (worldActive) {
                // No modo 3D o menu pode sair da tela: ele fica parado no espaço.
                panelLeft = left
                panelTop = top
            } else {
                val maxLeft = max(margin, iw - margin - panelW)
                val minTop = if (windowUi()) margin + gap * 2.2f else margin
                val maxTop = max(minTop, ih - margin - panelH - gap * 2.5f)
                panelLeft = left.coerceIn(margin, maxLeft)
                panelTop = top.coerceIn(minTop, maxTop)
            }
            if (windowUi()) pHandleW = max(panelW * 0.30f, iconS * 1.1f)
            pHandleCX = panelLeft + panelW / 2f
            pHandleCY = panelTop + panelH + gap * 1.3f
            dotR = gap * 0.55f
            dotCX = pHandleCX - pHandleW / 2f - gap * 1.1f - dotR
            dotCY = pHandleCY
            micOn = isWebOpen() && !isTableOpen()
            micR = gap * 1.25f
            micCX = pHandleCX + pHandleW / 2f + gap * 1.1f + micR
            micCY = pHandleCY
            pillCX[1] = panelLeft + panelW / 2f
            pillCY[1] = panelTop - gap * 1.4f
            resetR = panelW * 0.05f
            resetCX = panelLeft + panelW - panelW * 0.075f
            resetCY = panelTop + panelW * 0.075f
            if (isTableOpen()) {
                // Mesa na frente de você: a "janela" é a tela inteira (sem vidro nem barrinhas) e os botões ficam nos cantos.
                panelLeft = 0f
                panelTop = 0f
                panelW = iw
                panelH = ih
                backR = u * 0.045f
                backCX = u * 0.075f
                backCY = u * 0.075f
                resetR = backR
                resetCX = iw - u * 0.075f
                resetCY = u * 0.075f
            }
            // Cantinho de baixo à direita (aumentar/diminuir): um arco em volta do canto arredondado da janela.
            if (!isTableOpen()) {
                cornerOn = true
                val crad = gap * 2f
                val cgr = crad + gap * 1.1f
                cornerCX = panelLeft + panelW - crad + cgr * 0.7071f
                cornerCY = panelTop + panelH - crad + cgr * 0.7071f
                cornerR = gap * 1.7f
            }
            // Abas e cartões de escolha do menu de configurações.
            val pad = panelW * 0.05f
            val cnt = optCount()
            optW = (panelW - pad * (cnt + 1)) / cnt
            optH = panelH * 0.60f
            optT = panelTop + panelH * 0.32f
            for (o in 0 until cnt) optL[o] = panelLeft + pad + o * (optW + pad)
            tabW = panelW * 0.16f
            tabH = panelH * 0.17f
            tabT = panelTop + panelH * 0.07f
            tabL[TAB_COUNT - 1] = panelLeft + panelW - pad - tabW
            for (t in TAB_COUNT - 2 downTo 0) tabL[t] = tabL[t + 1] - tabW - pad * 0.5f
        }
        if (openMenu == GAMES_ICON) {
            val tpad = panelW * 0.03f
            val tcnt = gameCount
            tileW = min((panelW - tpad * (tcnt + 1)) / tcnt, panelW * 0.42f)
            tileH = panelH * 0.60f
            tileT = panelTop + panelH * 0.32f
            for (g in 0 until tcnt) tileL[g] = panelLeft + tpad + g * (tileW + tpad)
        }
        if (popFor >= 0) {
            popW = iconS * 2.3f
            popRowH = iconS * 0.5f
            val pl = pillCX[popFor] - popW / 2f
            popL = if (worldActive) pl else pl.coerceIn(margin, max(margin, iw - margin - popW))
            popT = pillCY[popFor] + pillH / 2f + gap * 0.4f
        }
    }

    /** Procura, entre os apps instalados, os jogos da lista (pelo nome que aparece no celular). */
    private fun scanGames() {
        if (appGameBuiltIn.all { it }) return      // só jogos do próprio app: nada para procurar no celular
        try {
            val pm = appCtx.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(main, 0)
            for (g in appGameNames.indices) {
                appGameIntent[g] = null
                if (appGameBuiltIn[g]) continue
                search@ for (key in appGameKeys[g]) {
                    for (ri in apps) {
                        val pkg = ri.activityInfo.packageName
                        if (pkg == appCtx.packageName) continue
                        if (ri.loadLabel(pm).toString().contains(key, ignoreCase = true)) {
                            val found = pm.getLaunchIntentForPackage(pkg)
                            if (found != null) {
                                appGameIntent[g] = found
                                break@search
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            for (g in appGameNames.indices) appGameIntent[g] = null
        }
    }

    /**
     * Abre o jogo. Os do próprio app (Blocos) abrem aqui dentro; os instalados no celular tomam a tela
     * (para voltar ao AETHER MR use o botão voltar/início do celular).
     */
    private fun launchGame(g: Int, iw: Float, ih: Float) {
        if (appGameBuiltIn[g]) {
            toggleMenu(appGameMenu[g], iw, ih)
            return
        }
        val intent = appGameIntent[g] ?: return
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appCtx.startActivity(intent)
        } catch (e: Exception) {
        }
    }

    /** Abre o menu `target` (ou fecha, se for NONE). Cuida das coisas que mudam junto (jogo, ••• aberto). */
    private fun toggleMenu(target: Int, iw: Float, ih: Float) {
        val prevMenu = openMenu
        openMenu = target
        popFor = -1
        val wasTable = isTableMenu(prevMenu)
        if (wasTable && !isTableOpen()) anchorsPending = true                       // a barra volta para a sua frente
        if (isTableOpen()) headRefReady = false                                     // olhar daqui é o lado "de frente"
        if (openMenu == SHOOT_MENU || openMenu == PHYS_MENU || openMenu == ROBOT_MENU) {
            // A mesa do tiro, a da física e o robô sempre abrem no ângulo inicial, com tudo no lugar.
            if (openMenu == SHOOT_MENU) resetShoot() else if (openMenu == PHYS_MENU) resetPhys() else resetRobot()
        }
        if (openMenu == GAMES_ICON) scanGames()                                     // vê de novo o que está instalado
        if (isTableOpen()) {
            // A mesa fica na frente de você, na distância normal (nada de menu afastado ou aproximado).
            camYaw = 0f
            camElev = FP_PITCH0
            depthTarget = 1f
            depthZ = 1f
            grabbed = NONE
        }
    }

    /** Escolheu um item da lista do •••. */
    private fun runPopItem(owner: Int, item: Int, iw: Float, ih: Float) {
        if (owner == 0) {
            if (item == 0) {
                // Centralizar: a janela inicial e os menus voltam para o lugar padrão.
                if (worldActive) anchorsPending = true else relocateBarForLayout(iw, ih)
            } else {
                toggleMenu(SETTINGS_ICON, iw, ih)
            }
        } else if (openMenu != NONE) {
            if (item == 0) panelMoved[openMenu] = false else toggleMenu(NONE, iw, ih)
        }
        popFor = -1
    }

    /** Câmera bem desfocada (para o vidro fosco): reduz a imagem duas vezes e depois estica. */
    private fun makeBlur(src: Bitmap): Bitmap? {
        return try {
            val w1 = max(1, src.width / 4)
            val h1 = max(1, src.height / 4)
            val a = Bitmap.createScaledBitmap(src, w1, h1, true)
            Bitmap.createScaledBitmap(a, max(1, w1 / 4), max(1, h1 / 4), true)
        } catch (e: Exception) {
            null
        }
    }

    /** Formatos em que o menu abre ao lado da barra (e não em cima dela). */
    private fun isSideLayout(): Boolean = menuLayout == LAYOUT_VERTICAL || menuLayout == LAYOUT_GRID || menuLayout == LAYOUT_WRIST

    /** Formatos com janelas de vidro (••• em cima, bolinha que fecha e barrinha embaixo): "Janela" e "Pulso". */
    private fun windowUi(): Boolean = menuLayout == LAYOUT_GRID || menuLayout == LAYOUT_WRIST

    /**
     * Menu no pulso: escolhe a mão que carrega a barra e acompanha o pulso dela.
     * A primeira mão que aparece carrega o menu (se aparecerem duas ao mesmo tempo, a que está mais à esquerda na
     * imagem) e continua com ele enquanto estiver à vista; a outra mão é a que toca os ícones. Se a mão some, o menu
     * espera um pouco (WRIST_HOLD_MS) antes de passar para outra.
     */
    private fun updateWrist(iw: Float, ih: Float) {
        if (menuLayout != LAYOUT_WRIST) {
            wristHave = false
            wristVis = 0f
            return
        }
        val res = result
        val now = SystemClock.uptimeMillis()
        val stick = min(iw, ih) * 0.40f
        var same = -1
        var sameD = Float.MAX_VALUE
        var left = -1
        var leftX = Float.MAX_VALUE
        if (res != null) {
            var count = 0
            for (hand in res.landmarks()) {
                val idx = count++
                if (hand.size <= MIDDLE_MCP) continue
                val wx = hand[WRIST].x() * iw
                val wy = hand[WRIST].y() * ih
                if (wristHave) {
                    val d = hypot(wx - wristRawX, wy - wristRawY)
                    if (d < sameD) {
                        sameD = d
                        same = idx
                    }
                }
                if (wx < leftX) {
                    leftX = wx
                    left = idx
                }
            }
        }
        val continuing = same >= 0 && sameD <= stick
        val waiting = wristHave && !continuing && now - wristSeenAt < WRIST_HOLD_MS
        val use = if (continuing) same else if (waiting) -1 else left
        if (use >= 0 && res != null) {
            val hand = res.landmarks()[use]
            val wx = hand[WRIST].x() * iw
            val wy = hand[WRIST].y() * ih
            val mx = hand[MIDDLE_MCP].x() * iw
            val my = hand[MIDDLE_MCP].y() * ih
            val hs = hypot(wx - mx, wy - my)
            if (hs > 1f) {
                val dx = (wx - mx) / hs
                val dy = (wy - my) / hs
                if (continuing) {
                    wristSX += (wx - wristSX) * 0.5f
                    wristSY += (wy - wristSY) * 0.5f
                    wristDX += (dx - wristDX) * 0.35f
                    wristDY += (dy - wristDY) * 0.35f
                    val len = hypot(wristDX, wristDY)
                    if (len > 0.01f) {
                        wristDX /= len
                        wristDY /= len
                    }
                    wristHS += (hs - wristHS) * 0.3f
                } else {
                    wristSX = wx
                    wristSY = wy
                    wristDX = dx
                    wristDY = dy
                    wristHS = hs
                }
                wristRawX = wx
                wristRawY = wy
                wristHave = true
                wristSeenAt = now
            }
        } else if (!waiting) {
            wristHave = false
        }
    }

    /** Quantos cartões a aba aberta das configurações tem. */
    private fun optCount(): Int = when (settingsTab) {
        0 -> STYLE_COUNT
        1 -> LAYOUT_COUNT
        else -> WORLD_COUNT
    }

    /** Limita a altura (0 a 1) do centro da barra para ela e a barrinha dela caberem na tela. */
    private fun clampBarNY(v: Float, ih: Float): Float {
        if (menuLayout == LAYOUT_HORIZONTAL || menuLayout == LAYOUT_WRIST) return v.coerceIn(0.10f, 0.82f)
        // Barra mais alta (arco ou vertical): ela e a barrinha de baixo precisam caber na tela.
        val lo = (barH / 2f + iconS * 0.2f) / ih
        val hi = 1f - (barH / 2f + gap * 1.2f + iconS * 0.15f) / ih
        return v.coerceIn(lo, max(lo, hi))
    }

    /** Onde a barra fica por padrão: no meio (horizontal e arco) ou na esquerda (vertical). */
    private fun barDefaultX(): Float = when (menuLayout) {
        LAYOUT_VERTICAL -> 0.12f
        LAYOUT_GRID -> 0.22f     // à esquerda: os menus abrem ao lado, à direita
        else -> 0.5f
    }

    private fun barDefaultY(): Float = when (menuLayout) {
        LAYOUT_VERTICAL, LAYOUT_GRID -> 0.5f
        LAYOUT_WRIST -> 0.42f    // onde as janelas abrem (a barra do pulso anda com a mão)
        LAYOUT_ARC -> 0.67f      // o arco é mais alto: desce um pouco para sobrar espaço para o menu em cima
        else -> 0.55f
    }

    /** Depois de trocar o formato da barra, leva a barra para o lugar padrão desse formato. */
    private fun relocateBarForLayout(iw: Float, ih: Float) {
        panelMoved.fill(false)
        if (worldActive) {
            unproject(iw * barDefaultX(), ih * barDefaultY(), iw, ih, barDir)
        } else {
            barNX = barDefaultX()
            barNY = barDefaultY()
        }
    }

    /** Ao abrir o jogo, a barra fica presa à tela e desce, para sobrar espaço em cima (a janela do jogo é grande). */
    private fun lowerBarForGame(iw: Float, ih: Float) {
        val halfW = min(barW / 2f / iw, 0.49f)
        barNX = (barCX / iw).coerceIn(halfW, 1f - halfW)
        barNY = if (isSideLayout()) clampBarNY(barCY / ih, ih) else clampBarNY(max(barCY, ih * GAME_BAR_Y) / ih, ih)
    }

    /**
     * Calcula onde está cada peça, se o dedo indicador encosta nelas
     * e se a pinça está segurando algo.
     */
    private fun updateScene(iw: Float, ih: Float) {
        sceneReady = iw > 1f && ih > 1f
        if (!sceneReady) return

        handleH = max(min(iw, ih) * 0.012f, 5f)

        if (!barInit) {
            barInit = true
            barNX = barDefaultX()
            barNY = barDefaultY()
        }
        if (worldActive && anchorsPending) {
            // Põe a barra no lugar padrão da imagem de agora, parada no espaço.
            unproject(iw * barDefaultX(), ih * barDefaultY(), iw, ih, barDir)
            panelMoved.fill(false)
            anchorsPending = false
        }
        // Distância do menu: anda suave até o alvo.
        val dd = depthTarget - depthZ
        if (abs(dd) > 0.002f) {
            depthZ += dd * DEPTH_EASE
            depthSettling = true
        } else {
            depthZ = depthTarget
            depthSettling = false
        }
        // Andar: o menu chega mais perto (ou se afasta) suavemente conforme você anda.
        val walkGoal = if (worldActive) walkTarget else 0f
        val wd = walkGoal - walkSmooth
        if (abs(wd) > 0.002f) {
            walkSmooth += wd * WALK_EASE
            depthSettling = true
        } else {
            walkSmooth = walkGoal
        }
        if (abs(walkSmooth - walkShown) > 0.05f) {
            walkShown = walkSmooth
            depthShowUntil = SystemClock.uptimeMillis() + DEPTH_LABEL_MS
        }
        updateWrist(iw, ih)
        applyGeometry(iw, ih)
        updateDepthPivot(iw, ih)

        for (i in 0 until ICON_SHOWN) iconTouch[i] = false
        for (b in 0 until GAME_BLOCKS) gTouch[b] = false
        for (o in 0 until OPT_MAX) optTouch[o] = false
        tabTouch.fill(false)
        for (g in appGameNames.indices) tileTouch[g] = false
        pillTouch[0] = false
        pillTouch[1] = false
        popTouch[0] = false
        popTouch[1] = false
        dotTouch = false
        cornerTouch = false
        micTouch = false
        resetTouch = false
        backTouch = false
        var handleTouch = false
        var pHandleTouch = false
        pinchCount = 0
        for (h in 0 until MAX_HANDS) robHandOk[h] = false
        var seenHands = 0

        val res = result
        if (res != null) {
            for (hand in res.landmarks()) {
                val hIdx = seenHands++
                if (hand.size <= MIDDLE_MCP) continue
                if (openMenu == ROBOT_MENU && hand.size >= 21 && hIdx < MAX_HANDS) {
                    // O jogo do robô usa todos os pontos da mão (em pixels da imagem) para ver o sinal de paz.
                    for (k in 0 until 21) {
                        robLmX[hIdx * 21 + k] = hand[k].x() * iw
                        robLmY[hIdx * 21 + k] = hand[k].y() * ih
                    }
                    robHandOk[hIdx] = true
                }
                if (hand.size >= 21 && hIdx < MAX_HANDS && (openMenu == SHOOT_MENU || openMenu == PHYS_MENU)) {
                    for (k in 0 until 21) {
                        gunTmpX[k] = hand[k].x() * iw
                        gunTmpY[k] = hand[k].y() * ih
                        gunTmpZ[k] = hand[k].z() * iw      // profundidade: na mesma escala do x (negativo = mais perto)
                    }
                    updateGunHand(hIdx, gunTmpX, gunTmpY, gunTmpZ)
                    if (openMenu == PHYS_MENU) {
                        // O jogo de física usa todos os pontos da mão (em pixels da imagem).
                        for (k in 0 until 21) {
                            physLmX[hIdx * 21 + k] = gunTmpX[k]
                            physLmY[hIdx * 21 + k] = gunTmpY[k]
                        }
                    }
                } else if (hIdx < MAX_HANDS) {
                    gunOn[hIdx] = false
                    gunCnt[hIdx] = 0
                }
                // Mão fechada segurando a pistola: não é pinça e não encosta nos menus.
                if (hIdx < MAX_HANDS && gunOn[hIdx]) continue

                // Dedo indicador encostando?
                val rawFx = hand[INDEX_TIP].x() * iw
                val rawFy = hand[INDEX_TIP].y() * ih
                val fx = layoutX(rawFx)
                val fy = layoutY(rawFy)
                val tableUi = isTableOpen()      // jogo de mesa: a barra de ícones e as barrinhas somem, não tocam em nada
                if (!tableUi) for (i in 0 until ICON_SHOWN) {
                    if (abs(fx - iconCX[i]) <= barIconS * 0.55f && abs(fy - iconCY[i]) <= barIconS * 0.55f) {
                        iconTouch[i] = true
                    }
                }
                if (!tableUi && abs(fx - handleCX) <= handleW / 2f && abs(fy - handleCY) <= iconS * 0.5f) {
                    handleTouch = true
                }
                if (tableUi && hypot(fx - backCX, fy - backCY) <= backR * 1.5f) backTouch = true
                if (!tableUi && cornerOn && hypot(fx - cornerCX, fy - cornerCY) <= cornerR * 1.25f) cornerTouch = true
                if (!tableUi && micOn && hypot(fx - micCX, fy - micCY) <= micR * 1.3f) micTouch = true
                if (windowUi() && !tableUi) {
                    for (w in 0..1) {
                        if (w == 1 && openMenu == NONE) continue
                        if (abs(fx - pillCX[w]) <= pillW / 2f && abs(fy - pillCY[w]) <= pillH) pillTouch[w] = true
                    }
                    if (openMenu != NONE && abs(fx - dotCX) <= dotR * 1.6f && abs(fy - dotCY) <= dotR * 1.6f) dotTouch = true
                    if (popFor >= 0) {
                        for (it in 0..1) {
                            val ty0 = popT + it * popRowH
                            if (fx >= popL && fx <= popL + popW && fy >= ty0 && fy <= ty0 + popRowH) popTouch[it] = true
                        }
                    }
                }
                if (openMenu == GAMES_ICON) {
                    for (g in 0 until gameCount) {
                        if (fx >= tileL[g] && fx <= tileL[g] + tileW && fy >= tileT && fy <= tileT + tileH) tileTouch[g] = true
                    }
                }
                if (isSettingsOpen()) {
                    for (o in 0 until optCount()) {
                        if (fx >= optL[o] && fx <= optL[o] + optW && fy >= optT && fy <= optT + optH) optTouch[o] = true
                    }
                    for (t in 0 until TAB_COUNT) {
                        if (fx >= tabL[t] && fx <= tabL[t] + tabW && fy >= tabT && fy <= tabT + tabH) tabTouch[t] = true
                    }
                }
                if (isGameOpen()) {
                    val hb = pickBlock(fx, fy, 0f)
                    if (hb >= 0) gTouch[hb] = true
                    if (abs(fx - resetCX) <= resetR * 1.4f && abs(fy - resetCY) <= resetR * 1.4f) resetTouch = true
                }

                // Pinça: distância polegar-indicador comparada com o tamanho da mão.
                val tx = hand[THUMB_TIP].x() * iw
                val ty = hand[THUMB_TIP].y() * ih
                val handSize = hypot(
                    (hand[WRIST].x() - hand[MIDDLE_MCP].x()) * iw,
                    (hand[WRIST].y() - hand[MIDDLE_MCP].y()) * ih
                )
                if (handSize > 1f && pinchCount < MAX_HANDS) {
                    val ratio = hypot(tx - rawFx, ty - rawFy) / handSize
                    // Histerese: precisa fechar mais para pegar do que para soltar.
                    val limit = if (grabbed != NONE) PINCH_RELEASE else PINCH_START
                    if (ratio < limit) {
                        pinchSX[pinchCount] = (tx + rawFx) / 2f
                        pinchSY[pinchCount] = (ty + rawFy) / 2f
                        pinchSize[pinchCount] = handSize
                        pinchX[pinchCount] = layoutX(pinchSX[pinchCount])
                        pinchY[pinchCount] = layoutY(pinchSY[pinchCount])
                        pinchCount++
                    }
                }
            }
        }
        for (h in seenHands until MAX_HANDS) {
            gunOn[h] = false
            gunCnt[h] = 0
        }
        if (openMenu == SHOOT_MENU) stepShoot(iw, ih, seenHands) else resetShoot()
        if (openMenu == PHYS_MENU) stepPhys(iw, ih, seenHands) else physInit = false
        if (openMenu == ROBOT_MENU) stepRobot(iw, ih, seenHands) else robotInit = false

        if ((grabbed == GAME_BLOCK || grabbed == GAME_RESET || grabbed == GAME_ORBIT) &&
            (!isGameOpen() || (grabbed == GAME_BLOCK && gameHeld < 0))
        ) {
            grabbed = NONE
            gameHeld = -1
        }
        if (grabbed == TABLE_BACK && !isTableOpen()) grabbed = NONE
        if (grabbed == ROBOT_PART && (openMenu != ROBOT_MENU || robHeld < 0)) {
            grabbed = NONE
            robHeld = -1
        }
        if (grabbed == PANEL_CORNER && (openMenu == NONE || isTableOpen())) grabbed = NONE
        if (grabbed == MIC_BTN && (!isWebOpen() || isTableOpen())) grabbed = NONE
        if (grabbed == APP_TILE && (openMenu != GAMES_ICON || tileHeld < 0)) {
            grabbed = NONE
            tileHeld = -1
        }
        if (((grabbed == PILL || grabbed == DOT || grabbed == POP) && !windowUi()) ||
            (grabbed == DOT && openMenu == NONE) || (grabbed == POP && popFor < 0)
        ) {
            grabbed = NONE
            pillHeld = -1
            popHeld = -1
        }
        if ((grabbed == SET_OPT && (!isSettingsOpen() || optHeld < 0)) ||
            (grabbed == SET_TAB && (!isSettingsOpen() || tabHeld < 0))
        ) {
            grabbed = NONE
            optHeld = -1
            tabHeld = -1
        }

        if (grabbed == NONE) {
            // Tenta pegar: um ícone (toque), a barrinha da barra ou a barrinha do menu aberto.
            var best = NONE
            var bestDist = Float.MAX_VALUE
            var bestIdx = -1
            val reach = barIconS * 0.65f
            if (!isTableOpen()) for (p in 0 until pinchCount) {
                val px = pinchX[p]
                val py = pinchY[p]
                for (i in 0 until ICON_SHOWN) {
                    if (abs(px - iconCX[i]) <= reach && abs(py - iconCY[i]) <= reach) {
                        val d = hypot(px - iconCX[i], py - iconCY[i])
                        if (d < bestDist) { best = i; bestDist = d; bestIdx = p }
                    }
                }
                // Soma iconS nas barrinhas para o ícone ganhar quando estiverem no mesmo ponto.
                if (abs(px - handleCX) <= handleW / 2f + iconS * 0.3f && abs(py - handleCY) <= iconS * 0.5f) {
                    val d = hypot(px - handleCX, py - handleCY) + iconS
                    if (d < bestDist) { best = HANDLE; bestDist = d; bestIdx = p }
                }
                if (openMenu != NONE &&
                    abs(px - pHandleCX) <= pHandleW / 2f + iconS * 0.3f && abs(py - pHandleCY) <= iconS * 0.5f
                ) {
                    val d = hypot(px - pHandleCX, py - pHandleCY) + iconS
                    if (d < bestDist) { best = PANEL_HANDLE; bestDist = d; bestIdx = p }
                }
                if (cornerOn && hypot(px - cornerCX, py - cornerCY) <= cornerR * 1.25f) {
                    val d = hypot(px - cornerCX, py - cornerCY)
                    if (d < bestDist) { best = PANEL_CORNER; bestDist = d; bestIdx = p }
                }
                if (micOn && hypot(px - micCX, py - micCY) <= micR * 1.7f) {
                    val d = hypot(px - micCX, py - micCY)
                    if (d < bestDist) { best = MIC_BTN; bestDist = d; bestIdx = p }
                }
                if (windowUi()) {
                    for (w in 0..1) {
                        if (w == 1 && openMenu == NONE) continue
                        if (abs(px - pillCX[w]) <= pillW / 2f + iconS * 0.15f && abs(py - pillCY[w]) <= pillH / 2f + iconS * 0.2f) {
                            val d = hypot(px - pillCX[w], py - pillCY[w]) + iconS * 0.5f
                            if (d < bestDist) { best = PILL; bestDist = d; bestIdx = p; pillHeld = w }
                        }
                    }
                    if (openMenu != NONE && abs(px - dotCX) <= dotR * 2.2f && abs(py - dotCY) <= dotR * 2.2f) {
                        val d = hypot(px - dotCX, py - dotCY) + iconS * 0.5f
                        if (d < bestDist) { best = DOT; bestDist = d; bestIdx = p }
                    }
                    if (popFor >= 0) {
                        for (it in 0..1) {
                            val ty0 = popT + it * popRowH
                            if (px >= popL && px <= popL + popW && py >= ty0 && py <= ty0 + popRowH) {
                                best = POP
                                bestDist = 0f
                                bestIdx = p
                                popHeld = it
                            }
                        }
                    }
                }
            }
            if (best == NONE && isWebOpen()) {
                // Pinça dentro do YouTube: funciona como o dedo na tela.
                for (p in 0 until pinchCount) {
                    if (pinchX[p] in panelLeft..(panelLeft + panelW) &&
                        pinchY[p] in panelTop..(panelTop + panelH)
                    ) {
                        best = PANEL_CONTENT
                        bestIdx = p
                        break
                    }
                }
            }
            if (best == NONE && isSettingsOpen()) {
                // Pinça numa aba ou num cartão de escolha.
                val tol = iconS * 0.1f
                for (p in 0 until pinchCount) {
                    for (t in 0 until TAB_COUNT) {
                        if (pinchX[p] >= tabL[t] - tol && pinchX[p] <= tabL[t] + tabW + tol &&
                            pinchY[p] >= tabT - tol && pinchY[p] <= tabT + tabH + tol
                        ) {
                            best = SET_TAB
                            bestIdx = p
                            tabHeld = t
                            break
                        }
                    }
                    if (best != NONE) break
                    for (o in 0 until optCount()) {
                        if (pinchX[p] >= optL[o] - tol && pinchX[p] <= optL[o] + optW + tol &&
                            pinchY[p] >= optT - tol && pinchY[p] <= optT + optH + tol
                        ) {
                            best = SET_OPT
                            bestIdx = p
                            optHeld = o
                            break
                        }
                    }
                    if (best != NONE) break
                }
            }
            if (best == NONE && openMenu == GAMES_ICON) {
                // Pinça num jogo da lista.
                val tol = iconS * 0.1f
                for (p in 0 until pinchCount) {
                    for (g in 0 until gameCount) {
                        if (pinchX[p] >= tileL[g] - tol && pinchX[p] <= tileL[g] + tileW + tol &&
                            pinchY[p] >= tileT - tol && pinchY[p] <= tileT + tileH + tol
                        ) {
                            best = APP_TILE
                            bestIdx = p
                            tileHeld = g
                            break
                        }
                    }
                    if (best != NONE) break
                }
            }
            if (best == NONE && isTableOpen()) {
                // Pinça no botão de voltar (todos os jogos de mesa) e, no jogo de blocos, no de reiniciar ou num bloco.
                val tol = iconS * 0.15f
                for (p in 0 until pinchCount) {
                    if (hypot(pinchX[p] - backCX, pinchY[p] - backCY) <= backR * 1.6f) {
                        best = TABLE_BACK
                        bestIdx = p
                        break
                    }
                    if (openMenu == ROBOT_MENU) {
                        // Jogo do robô: pinça numa peça (com o robô desmontado).
                        val rp = pickRobotPart(pinchX[p], pinchY[p])
                        if (rp >= 0) {
                            best = ROBOT_PART
                            bestIdx = p
                            robHeld = rp
                            break
                        }
                        continue
                    }
                    if (!isGameOpen()) continue
                    if (abs(pinchX[p] - resetCX) <= resetR * 1.4f && abs(pinchY[p] - resetCY) <= resetR * 1.4f) {
                        best = GAME_RESET
                        bestIdx = p
                        break
                    }
                    val b = pickBlock(pinchX[p], pinchY[p], tol)
                    if (b >= 0) {
                        best = GAME_BLOCK
                        bestIdx = p
                        gameHeld = b
                        break
                    }
                }
            }
            if (best != NONE) {
                grabbed = best
                grabStartTime = SystemClock.uptimeMillis()
                grabStartX = pinchX[bestIdx]
                grabStartY = pinchY[bestIdx]
                tapCancelled = false
                when (best) {
                    HANDLE -> {
                        grabOffsetX = barCX - pinchSX[bestIdx]
                        grabOffsetY = barCY - pinchSY[bestIdx]
                        depthGrabZ = depthTarget
                        depthGrabSize = pinchSize[bestIdx]
                        depthSmoothRatio = 1f
                    }
                    PANEL_HANDLE -> {
                        grabOffsetX = screenX(panelLeft + panelW / 2f) - pinchSX[bestIdx]
                        grabOffsetY = screenY(panelTop + panelH / 2f) - pinchSY[bestIdx]
                        depthGrabZ = depthTarget
                        depthGrabSize = pinchSize[bestIdx]
                        depthSmoothRatio = 1f
                    }
                    PANEL_CORNER -> {
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                        resizeL0 = panelLeft
                        resizeT0 = panelTop
                        resizeOffX = panelLeft + panelW - pinchX[bestIdx]
                        resizeOffY = panelTop + panelH - pinchY[bestIdx]
                    }
                    GAME_BLOCK -> {
                        val b = gameHeld
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                        lastGameX = pinchX[bestIdx]
                        lastGameY = pinchY[bestIdx]
                        gVX[b] = 0f
                        gVZ[b] = 0f
                        gVY[b] = 0f
                        // O bloco sobe reto; depois ele acompanha o movimento da mão no plano da altura de carregar.
                        if (gameRayPlane(pinchX[bestIdx], pinchY[bestIdx], GAME_CARRY_Y + GAME_BH / 2f, hit2)) {
                            holdDX = gCX[b] - hit2[0]
                            holdDZ = gCZ[b] - hit2[1]
                        } else {
                            holdDX = 0f
                            holdDZ = 0f
                        }
                    }
                    ROBOT_PART -> {
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                        lastGameX = pinchX[bestIdx]
                        lastGameY = pinchY[bestIdx]
                        startRobotDrag(pinchX[bestIdx], pinchY[bestIdx], pinchSize[bestIdx])
                    }
                    GAME_ORBIT -> {
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                        lastGameX = pinchX[bestIdx]
                        lastGameY = pinchY[bestIdx]
                        orbitStartYaw = camYawManual
                        orbitStartElev = camElevManual
                    }
                    PANEL_CONTENT -> {
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                        lastWebPX = pinchX[bestIdx]
                        lastWebPY = pinchY[bestIdx]
                        emitWebTouch(MotionEvent.ACTION_DOWN, lastWebPX, lastWebPY)
                    }
                    else -> {
                        grabOffsetX = 0f
                        grabOffsetY = 0f
                    }
                }
            }
        } else {
            if (pinchCount == 0) {
                // Soltou. Pinça rápida num ícone, sem a mão se afastar = toque: abre/fecha o menu.
                if (grabbed in 0 until ICON_SHOWN && !tapCancelled &&
                    SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                ) {
                    toggleMenu(if (openMenu == grabbed) NONE else grabbed, iw, ih)
                }
                if ((grabbed == PILL || grabbed == DOT || grabbed == POP) && !tapCancelled &&
                    SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                ) {
                    when (grabbed) {
                        PILL -> if (pillHeld >= 0) popFor = if (popFor == pillHeld) -1 else pillHeld
                        DOT -> toggleMenu(NONE, iw, ih)
                        else -> if (popHeld >= 0 && popFor >= 0) runPopItem(popFor, popHeld, iw, ih)
                    }
                }
                if (grabbed == PILL) pillHeld = -1
                if (grabbed == POP) popHeld = -1
                if (grabbed == GAME_RESET && !tapCancelled &&
                    SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                ) {
                    resetGame()
                }
                if (grabbed == TABLE_BACK && !tapCancelled &&
                    SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                ) {
                    toggleMenu(GAMES_ICON, iw, ih)      // pinça rápida no botão de voltar: volta para a lista de Jogos
                }
                if (grabbed == MIC_BTN && !tapCancelled &&
                    SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                ) {
                    onVoiceSearch?.invoke()             // pinça rápida no microfone: ouvir e buscar no YouTube
                }
                if (grabbed == GAME_BLOCK) {
                    gameHeld = -1   // soltou: o bloco cai
                }
                if (grabbed == ROBOT_PART) {
                    robHeld = -1    // soltou: a peça fica flutuando onde está
                }
                if (grabbed == SET_OPT) {
                    if (optHeld >= 0 && !tapCancelled &&
                        SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                    ) {
                        // Pinça rápida no cartão: escolhe essa opção.
                        if (settingsTab == 0) {
                            handStyle = optHeld
                        } else if (settingsTab == 2) {
                            virtualWorld = optHeld == 1          // 0 = câmera (mundo real), 1 = mundo virtual
                        } else if (LAYOUT_ORDER[optHeld] != menuLayout) {
                            menuLayout = LAYOUT_ORDER[optHeld]
                            relocateBarForLayout(iw, ih)
                        }
                    }
                    optHeld = -1
                }
                if (grabbed == SET_TAB) {
                    if (tabHeld >= 0 && !tapCancelled &&
                        SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                    ) {
                        settingsTab = tabHeld
                    }
                    tabHeld = -1
                }
                if (grabbed == APP_TILE) {
                    if (tileHeld >= 0 && !tapCancelled &&
                        SystemClock.uptimeMillis() - grabStartTime <= TAP_MAX_MS
                    ) {
                        launchGame(tileHeld, iw, ih)   // pinça rápida: abre o jogo
                    }
                    tileHeld = -1
                }
                if (grabbed == PANEL_CONTENT) {
                    emitWebTouch(MotionEvent.ACTION_UP, lastWebPX, lastWebPY)
                }
                if (grabbed == PANEL_CORNER && openMenu != NONE) {
                    prefs.edit().putFloat("panel_scale_$openMenu", panelScale[openMenu]).apply()   // lembra o tamanho
                }
                grabbed = NONE
                applyGeometry(iw, ih)
            } else {
                // Onde a pinça deveria estar se ela estivesse acompanhando a peça segurada.
                val expectedX: Float
                val expectedY: Float
                when (grabbed) {
                    HANDLE -> {
                        expectedX = barCX - grabOffsetX
                        expectedY = barCY - grabOffsetY
                    }
                    PANEL_HANDLE -> {
                        expectedX = screenX(panelLeft + panelW / 2f) - grabOffsetX
                        expectedY = screenY(panelTop + panelH / 2f) - grabOffsetY
                    }
                    PANEL_CONTENT -> {
                        expectedX = lastWebPX
                        expectedY = lastWebPY
                    }
                    PANEL_CORNER -> {
                        expectedX = panelLeft + panelW - resizeOffX
                        expectedY = panelTop + panelH - resizeOffY
                    }
                    GAME_BLOCK, GAME_ORBIT, ROBOT_PART -> {
                        expectedX = lastGameX
                        expectedY = lastGameY
                    }
                    else -> {
                        expectedX = grabStartX
                        expectedY = grabStartY
                    }
                }
                var idx = 0
                var bestDist = Float.MAX_VALUE
                val onScreen = grabbed == HANDLE || grabbed == PANEL_HANDLE
                for (p in 0 until pinchCount) {
                    val d = if (onScreen) hypot(pinchSX[p] - expectedX, pinchSY[p] - expectedY)
                            else hypot(pinchX[p] - expectedX, pinchY[p] - expectedY)
                    if (d < bestDist) { bestDist = d; idx = p }
                }

                when (grabbed) {
                    HANDLE -> {
                        updateDepthFromHand(pinchSize[idx])
                        val cx = pinchSX[idx] + grabOffsetX
                        val cy = pinchSY[idx] + grabOffsetY
                        if (worldActive) {
                            unproject(cx, cy, iw, ih, barDir)
                        } else {
                            val halfW = min(barW / 2f / iw, 0.49f)
                            barNX = (cx / iw).coerceIn(halfW, 1f - halfW)
                            barNY = clampBarNY(cy / ih, ih)
                        }
                    }
                    PANEL_HANDLE -> {
                        val m = openMenu
                        if (m != NONE) {
                            updateDepthFromHand(pinchSize[idx])
                            val cx = layoutX(pinchSX[idx] + grabOffsetX)
                            val cy = layoutY(pinchSY[idx] + grabOffsetY)
                            panelMoved[m] = true
                            if (worldActive) {
                                unproject(cx, cy, iw, ih, panelDir[m])
                            } else {
                                panelNX[m] = (cx / iw).coerceIn(0f, 1f)
                                panelNY[m] = (cy / ih).coerceIn(0f, 1f)
                            }
                        }
                    }
                    PANEL_CORNER -> {
                        val m = openMenu
                        if (m != NONE && panelBaseW > 1f && panelBaseH > 1f) {
                            // O canto de baixo à direita acompanha a pinça; o de cima à esquerda fica parado.
                            // O tamanho muda sem deformar (mesma proporção): usa a diagonal.
                            val cxr = pinchX[idx] + resizeOffX
                            val cyr = pinchY[idx] + resizeOffY
                            var s = ((cxr - resizeL0) * panelBaseW + (cyr - resizeT0) * panelBaseH) /
                                (panelBaseW * panelBaseW + panelBaseH * panelBaseH)
                            val mg = min(iw, ih) * 0.03f
                            val maxS = if (worldActive) PANEL_SCALE_MAX else min(
                                PANEL_SCALE_MAX,
                                max(1f, min((iw - mg - resizeL0) / panelBaseW, (ih - mg - gap * 2.5f - resizeT0) / panelBaseH))
                            )
                            s = s.coerceIn(PANEL_SCALE_MIN, maxS)
                            panelScale[m] = s
                            val ncx = resizeL0 + panelBaseW * s / 2f
                            val ncy = resizeT0 + panelBaseH * s / 2f
                            panelMoved[m] = true
                            if (worldActive) {
                                unproject(ncx, ncy, iw, ih, panelDir[m])
                            } else {
                                panelNX[m] = (ncx / iw).coerceIn(0f, 1f)
                                panelNY[m] = (ncy / ih).coerceIn(0f, 1f)
                            }
                        }
                    }
                    GAME_BLOCK -> {
                        val b = gameHeld
                        lastGameX = pinchX[idx]
                        lastGameY = pinchY[idx]
                        if (b >= 0 && gameRayPlane(pinchX[idx], pinchY[idx], GAME_CARRY_Y + GAME_BH / 2f, hit2)) {
                            val lx = TABLE_HALF - gSX[b] / 2f
                            val lz = TABLE_HALF - gSZ[b] / 2f
                            gCX[b] = (hit2[0] + holdDX).coerceIn(-lx, lx)
                            gCZ[b] = (hit2[1] + holdDZ).coerceIn(-lz, lz)
                        }
                    }
                    ROBOT_PART -> {
                        lastGameX = pinchX[idx]
                        lastGameY = pinchY[idx]
                        dragRobot(pinchX[idx], pinchY[idx], pinchSize[idx])
                    }
                    GAME_ORBIT -> {
                        lastGameX = pinchX[idx]
                        lastGameY = pinchY[idx]
                        camYawManual = orbitStartYaw + (pinchX[idx] - grabStartX) / panelW * ORBIT_YAW_PER_PANEL
                        camElevManual = (orbitStartElev + (pinchY[idx] - grabStartY) / panelW * ORBIT_ELEV_PER_PANEL)
                            .coerceIn(GAME_ELEV_MIN, GAME_ELEV_MAX)
                    }
                    PANEL_CONTENT -> {
                        lastWebPX = pinchX[idx].coerceIn(panelLeft, panelLeft + panelW)
                        lastWebPY = pinchY[idx].coerceIn(panelTop, panelTop + panelH)
                        emitWebTouch(MotionEvent.ACTION_MOVE, lastWebPX, lastWebPY)
                    }
                    else -> {
                        // Segurando um ícone: ele não se move; se a mão se afastar, cancela o toque.
                        if (!tapCancelled &&
                            hypot(pinchX[idx] - grabStartX, pinchY[idx] - grabStartY) > iconS * DRAG_START
                        ) {
                            tapCancelled = true
                        }
                    }
                }
                applyGeometry(iw, ih)
            }
        }

        if (isGameOpen()) {
            stepGame(iw, ih)
        } else {
            gameLastMs = 0L
        }

        for (i in 0 until ICON_SHOWN) {
            iconState[i] = if (grabbed == i) 2 else if (iconTouch[i]) 1 else 0
        }
        handleState = if (grabbed == HANDLE) 2 else if (handleTouch) 1 else 0
        pHandleState = if (grabbed == PANEL_HANDLE) 2 else if (pHandleTouch) 1 else 0

        updateAnimations()
    }

    /** Anima os ícones (crescem ao encostar) e a abertura/fechamento suave dos menus. */
    private fun updateAnimations() {
        val now = SystemClock.uptimeMillis()
        val dt = if (animLastMs == 0L) 0.016f else ((now - animLastMs) / 1000f).coerceIn(0.001f, 0.05f)
        animLastMs = now
        val kIcon = 1f - exp(-dt * 16f)
        var moving = false

        if (menuLayout == LAYOUT_WRIST) {
            // Menu no pulso: aparece quando a mão está à vista e some quando ela sai.
            val tv = if (wristHave && !isTableOpen()) 1f else 0f
            wristVis += (tv - wristVis) * kIcon
            if (abs(tv - wristVis) > 0.01f) {
                moving = true
            } else {
                wristVis = tv
            }
        }

        for (i in 0 until ICON_SHOWN) {
            val st = iconState[i]
            val targetScale = if (st == 2) 1.22f else if (st == 1) 1.12f else 1f
            val targetGlow = if (st == 0) 0f else 1f
            val targetDot = if (openMenu == i || (i == GAMES_ICON && isTableOpen())) 1f else 0f
            iconScale[i] += (targetScale - iconScale[i]) * kIcon
            iconGlow[i] += (targetGlow - iconGlow[i]) * kIcon
            iconDot[i] += (targetDot - iconDot[i]) * kIcon
            if (abs(targetScale - iconScale[i]) > 0.003f || abs(targetGlow - iconGlow[i]) > 0.01f ||
                abs(targetDot - iconDot[i]) > 0.01f
            ) {
                moving = true
            }
        }

        // Menu: abre e fecha suavemente. O YouTube (que é uma janela de verdade por cima) abre e fecha na hora.
        if (openMenu != NONE) {
            if (isWebOpen() || isTableOpen()) {
                shownMenu = openMenu
                panelAnim = 1f
            } else {
                if (shownMenu != openMenu) {
                    shownMenu = openMenu
                    panelAnim = min(panelAnim, 0.25f)   // trocar de menu: o novo "salta" de novo
                }
                panelAnim += (1f - panelAnim) * (1f - exp(-dt * 14f))
                if (panelAnim > 0.995f) panelAnim = 1f 
            }
        } else if (shownMenu != NONE) {
            if (isWebMenu(shownMenu) || isTableMenu(shownMenu)) {
                shownMenu = NONE
                panelAnim = 0f
            } else {
                panelAnim += (0f - panelAnim) * (1f - exp(-dt * 16f))
                if (panelAnim < 0.02f) {
                    panelAnim = 0f
                    shownMenu = NONE
                }
            }
        }
        if (popFor == 1 && openMenu == NONE) popFor = -1
        if (shownMenu != NONE && !isWebMenu(shownMenu) && !isTableMenu(shownMenu) && panelAnim in 0.005f..0.995f) moving = true
        animating = moving
    }

    /** Espalha os blocos pela mesa (eles caem de leve) e volta a câmera para o lado de frente. */
    private fun resetGame() {
        val sx = floatArrayOf(-0.30f, 0.05f, 0.32f, -0.28f, 0.22f)
        val sz = floatArrayOf(-0.28f, -0.30f, -0.22f, 0.25f, 0.28f)
        for (i in 0 until GAME_BLOCKS) {
            gCX[i] = sx[i]
            gCZ[i] = sz[i]
            gBY[i] = 0.15f + (i % 2) * 0.10f
            gVX[i] = 0f
            gVZ[i] = 0f
            gVY[i] = 0f
            gSupport[i] = -2
            gLevel[i] = 0
        }
        gameHeld = -1
        gameReady = true
        gameLastMs = 0L
        gameTower = 0
        camYaw = 0f
        camElev = FP_PITCH0
        headRefReady = false
    }

    // ---------- câmera e projeção ----------

    /**
     * Câmera em primeira pessoa: seus olhos ficam parados um pouco acima e à frente da mesa, olhando para baixo, e
     * a imagem da câmera do celular aparece atrás (a mesa fica "em cima" do mundo de verdade). Se houver giroscópio,
     * virar a cabeça mexe a câmera da mesa e ela fica parada no mesmo lugar do mundo; sem giroscópio, a mesa fica
     * parada na tela. A mesa tem lado 1,0 e o tampo é y = 0; x = direita, z = em sua direção.
     */
    private fun updateGameCamera(dt: Float, iw: Float, ih: Float) {
        var yawTarget = 0f
        var pitchTarget = FP_PITCH0
        if (rot != null) {
            unproject(iw * 0.5f, ih * 0.5f, iw, ih, tmp3)       // para onde você olha, no mundo
            val hy = atan2(tmp3[0], tmp3[1])
            val hp = asin(tmp3[2].coerceIn(-1f, 1f))
            if (!headRefReady) {
                headRefReady = true
                headYawLast = hy
                headYawAcc = 0f
                headPitch0 = hp
            }
            var d = hy - headYawLast
            while (d > PI_F) d -= TWO_PI_F
            while (d < -PI_F) d += TWO_PI_F
            headYawAcc += d
            headYawLast = hy
            // Virar a cabeça para a direita: a câmera da mesa gira para a direita (a mesa sai para a esquerda da tela).
            yawTarget = headYawAcc * HEAD_GAIN
            // Olhar mais para baixo = a câmera inclina mais para baixo.
            pitchTarget = FP_PITCH0 + (headPitch0 - hp)
        }
        pitchTarget = pitchTarget.coerceIn(0.05f, 1.3f)
        val k = min(1f, dt * 10f)
        camYaw += (yawTarget - camYaw) * k
        camElev += (pitchTarget - camElev) * k

        val cp = cos(camElev)
        val sn = sin(camElev)
        val sy = sin(camYaw)
        val cy = cos(camYaw)
        camE[0] = 0f
        camE[1] = FP_EYE_Y
        camE[2] = FP_EYE_Z
        camF[0] = sy * cp
        camF[1] = -sn
        camF[2] = -cy * cp
        camR[0] = cy
        camR[1] = 0f
        camR[2] = sy
        camU[0] = sy * sn
        camU[1] = cp
        camU[2] = -cy * sn

        // A tela toda é a "janela" da mesa, com a mesma abertura da câmera do celular (a mesa fica no tamanho certo).
        vpCX = panelLeft + panelW / 2f
        vpCY = panelTop + panelH / 2f
        vpF = focal(iw, ih)
    }

    /** Ponto da cena -> ponto na tela (em out). Devolve a distância até a câmera, ou -1 se estiver atrás dela. */
    private fun gameProject(x: Float, y: Float, z: Float, out: FloatArray): Float {
        val vx = x - camE[0]
        val vy = y - camE[1]
        val vz = z - camE[2]
        val zc = vx * camF[0] + vy * camF[1] + vz * camF[2]
        if (zc < 0.2f) {
            out[0] = vpCX
            out[1] = vpCY
            return -1f
        }
        out[0] = vpCX + vpF * (vx * camR[0] + vy * camR[1] + vz * camR[2]) / zc
        out[1] = vpCY - vpF * (vx * camU[0] + vy * camU[1] + vz * camU[2]) / zc
        return zc
    }

    /** Ponto da tela -> ponto (x, z) da cena na altura planeY. Devolve false se o raio não chega lá. */
    private fun gameRayPlane(px: Float, py: Float, planeY: Float, out: FloatArray): Boolean {
        val a = (px - vpCX) / vpF
        val b = -(py - vpCY) / vpF
        val dx = camF[0] + a * camR[0] + b * camU[0]
        val dy = camF[1] + a * camR[1] + b * camU[1]
        val dz = camF[2] + a * camR[2] + b * camU[2]
        if (dy > -0.02f) return false
        val t = (planeY - camE[1]) / dy
        out[0] = camE[0] + t * dx
        out[1] = camE[2] + t * dz
        return true
    }

    /** Calcula o retângulo de cada bloco na tela (para pegar com a pinça). */
    private fun updateGameRects() {
        for (i in 0 until GAME_BLOCKS) {
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (c in 0 until 8) {
                val x = gCX[i] + (if ((c and 1) == 0) -gSX[i] else gSX[i]) / 2f
                val y = gBY[i] + (if ((c and 2) == 0) 0f else GAME_BH)
                val z = gCZ[i] + (if ((c and 4) == 0) -gSZ[i] else gSZ[i]) / 2f
                gameProject(x, y, z, sp)
                minX = min(minX, sp[0])
                maxX = max(maxX, sp[0])
                minY = min(minY, sp[1])
                maxY = max(maxY, sp[1])
            }
            gMinX[i] = minX
            gMaxX[i] = maxX
            gMinY[i] = minY
            gMaxY[i] = maxY
            gDepth[i] = gameProject(gCX[i], gBY[i] + GAME_BH / 2f, gCZ[i], sp)
        }
    }

    /** Qual bloco está debaixo do ponto (x, y) da tela? O mais perto da câmera ganha. -1 = nenhum. */
    private fun pickBlock(x: Float, y: Float, tol: Float): Int {
        var best = -1
        var bestDepth = Float.MAX_VALUE
        for (i in 0 until GAME_BLOCKS) {
            if (gDepth[i] <= 0f) continue
            if (x >= gMinX[i] - tol && x <= gMaxX[i] + tol &&
                y >= gMinY[i] - tol && y <= gMaxY[i] + tol &&
                gDepth[i] < bestDepth
            ) {
                best = i
                bestDepth = gDepth[i]
            }
        }
        return best
    }

    // ---------- física ----------

    /** Altura em que o bloco i pararia se fosse solto agora (topo do que está embaixo dele). */
    private fun gameLandingY(i: Int): Float {
        var top = 0f
        for (j in 0 until GAME_BLOCKS) {
            if (j == i) continue
            val ovx = min(gCX[i] + gSX[i] / 2f, gCX[j] + gSX[j] / 2f) - max(gCX[i] - gSX[i] / 2f, gCX[j] - gSX[j] / 2f)
            val ovz = min(gCZ[i] + gSZ[i] / 2f, gCZ[j] + gSZ[j] / 2f) - max(gCZ[i] - gSZ[i] / 2f, gCZ[j] - gSZ[j] / 2f)
            if (ovx > 0f && ovz > 0f) top = max(top, gBY[j] + GAME_BH)
        }
        return top
    }

    /** Um passo do jogo: câmera, gravidade, blocos que empilham, escorregam, e a contagem da torre. */
    private fun stepGame(iw: Float, ih: Float) {
        if (!gameReady) resetGame()
        val now = SystemClock.uptimeMillis()
        val dt = if (gameLastMs == 0L) 0.016f else ((now - gameLastMs) / 1000f).coerceIn(0.001f, 0.05f)
        gameLastMs = now
        updateGameCamera(dt, iw, ih)

        val bh = GAME_BH
        val holding = grabbed == GAME_BLOCK && gameHeld >= 0

        // Ordem: do bloco mais baixo para o mais alto (os de baixo se acertam primeiro).
        for (k in 0 until GAME_BLOCKS) gOrder[k] = k
        for (a in 1 until GAME_BLOCKS) {
            val v = gOrder[a]
            var b = a - 1
            while (b >= 0 && gBY[gOrder[b]] > gBY[v]) {
                gOrder[b + 1] = gOrder[b]
                b--
            }
            gOrder[b + 1] = v
        }

        for (k in 0 until GAME_BLOCKS) {
            val i = gOrder[k]
            val hx = gSX[i] / 2f
            val hz = gSZ[i] / 2f
            if (holding && i == gameHeld) {
                // Bloco na sua mão: sobe até a altura de carregar.
                gBY[i] += (GAME_CARRY_Y - gBY[i]) * min(1f, 12f * dt)
                gVX[i] = 0f
                gVZ[i] = 0f
                gVY[i] = 0f
                gSupport[i] = -2
                continue
            }
            var supportTop = 0f
            var support = -1
            for (j in 0 until GAME_BLOCKS) {
                if (j == i) continue
                val ovx = min(gCX[i] + hx, gCX[j] + gSX[j] / 2f) - max(gCX[i] - hx, gCX[j] - gSX[j] / 2f)
                val ovz = min(gCZ[i] + hz, gCZ[j] + gSZ[j] / 2f) - max(gCZ[i] - hz, gCZ[j] - gSZ[j] / 2f)
                if (ovx <= 0f || ovz <= 0f) continue
                val topJ = gBY[j] + bh
                if (topJ > gBY[i] + bh * 0.5f) continue          // o outro não está embaixo de mim
                val dx = gCX[i] - gCX[j]
                val dz = gCZ[i] - gCZ[j]
                if (abs(dx) <= gSX[j] / 2f && abs(dz) <= gSZ[j] / 2f) {
                    // Meu centro está sobre ele: ele me segura.
                    if (topJ > supportTop) {
                        supportTop = topJ
                        support = j
                    }
                } else if (gBY[i] <= topJ + 0.01f) {
                    // Só a pontinha encosta: escorrega para o lado mais próximo e cai.
                    if (abs(dx) / gSX[j] >= abs(dz) / gSZ[j]) {
                        gVX[i] = if (dx < 0f) -GAME_SLIDE else GAME_SLIDE
                    } else {
                        gVZ[i] = if (dz < 0f) -GAME_SLIDE else GAME_SLIDE
                    }
                }
            }

            if (gBY[i] > supportTop + 0.0005f) {
                gVY[i] = min(gVY[i] + GAME_GRAVITY * dt, 3f)
                var ny = gBY[i] - gVY[i] * dt
                if (ny <= supportTop) {
                    ny = supportTop
                    gVY[i] = 0f
                    gSupport[i] = support
                } else {
                    gSupport[i] = -2
                }
                gBY[i] = ny
            } else {
                gBY[i] = supportTop
                gVY[i] = 0f
                gSupport[i] = support
            }

            gCX[i] = (gCX[i] + gVX[i] * dt).coerceIn(-TABLE_HALF + hx, TABLE_HALF - hx)
            gCZ[i] = (gCZ[i] + gVZ[i] * dt).coerceIn(-TABLE_HALF + hz, TABLE_HALF - hz)
            val damp = max(0f, 1f - 6f * dt)
            gVX[i] *= damp
            gVZ[i] *= damp
            if (abs(gVX[i]) < 0.01f) gVX[i] = 0f
            if (abs(gVZ[i]) < 0.01f) gVZ[i] = 0f
        }

        // Blocos no mesmo nível não ficam um dentro do outro (o bloco na sua mão não empurra: ele voa por cima).
        for (a in 0 until GAME_BLOCKS) {
            for (b in a + 1 until GAME_BLOCKS) {
                val ovx = min(gCX[a] + gSX[a] / 2f, gCX[b] + gSX[b] / 2f) - max(gCX[a] - gSX[a] / 2f, gCX[b] - gSX[b] / 2f)
                val ovz = min(gCZ[a] + gSZ[a] / 2f, gCZ[b] + gSZ[b] / 2f) - max(gCZ[a] - gSZ[a] / 2f, gCZ[b] - gSZ[b] / 2f)
                if (ovx <= 0f || ovz <= 0f) continue
                val ovy = min(gBY[a], gBY[b]) + bh - max(gBY[a], gBY[b])
                if (ovy <= bh * 0.5f) continue
                val wa: Float
                val wb: Float
                if (abs(gBY[a] - gBY[b]) < bh * 0.3f) {
                    wa = 0.5f
                    wb = 0.5f
                } else if (gBY[a] > gBY[b]) {
                    wa = 1f
                    wb = 0f
                } else {
                    wa = 0f
                    wb = 1f
                }
                if (ovx <= ovz) {
                    val push = ovx * min(1f, 12f * dt)
                    val sa = if (gCX[a] < gCX[b]) -1f else 1f
                    gCX[a] = (gCX[a] + sa * push * wa).coerceIn(-TABLE_HALF + gSX[a] / 2f, TABLE_HALF - gSX[a] / 2f)
                    gCX[b] = (gCX[b] - sa * push * wb).coerceIn(-TABLE_HALF + gSX[b] / 2f, TABLE_HALF - gSX[b] / 2f)
                } else {
                    val push = ovz * min(1f, 12f * dt)
                    val sa = if (gCZ[a] < gCZ[b]) -1f else 1f
                    gCZ[a] = (gCZ[a] + sa * push * wa).coerceIn(-TABLE_HALF + gSZ[a] / 2f, TABLE_HALF - gSZ[a] / 2f)
                    gCZ[b] = (gCZ[b] - sa * push * wb).coerceIn(-TABLE_HALF + gSZ[b] / 2f, TABLE_HALF - gSZ[b] / 2f)
                }
            }
        }

        // Altura da torre: quantos blocos seguidos estão empilhados sobre a mesa.
        var tower = 0
        for (k in 0 until GAME_BLOCKS) {
            val i = gOrder[k]
            val s = gSupport[i]
            gLevel[i] = when {
                holding && i == gameHeld -> 0
                s == -1 -> 1
                s >= 0 && gLevel[s] > 0 -> gLevel[s] + 1
                else -> 0
            }
            if (gLevel[i] > tower) tower = gLevel[i]
        }
        gameTower = tower
        if (tower > gameBest) gameBest = tower

        updateGameRects()
    }

    // ---------- desenho ----------

    private fun shade(c: Int, f: Float): Int = Color.rgb(
        min(255, (Color.red(c) * f).toInt()),
        min(255, (Color.green(c) * f).toInt()),
        min(255, (Color.blue(c) * f).toInt())
    )

    private fun setQuadPoint(k: Int, x: Float, y: Float, z: Float): Boolean {
        val d = gameProject(x, y, z, sp)
        pq[k * 2] = sp[0]
        pq[k * 2 + 1] = sp[1]
        return d > 0f
    }

    /** Desenha um quadrilátero da cena (4 pontos 3D). Deixa o contorno em facePath. */
    private fun quad(
        canvas: Canvas, color: Int, outline: Boolean,
        x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float
    ) {
        val a = setQuadPoint(0, x0, y0, z0)
        val b = setQuadPoint(1, x1, y1, z1)
        val c = setQuadPoint(2, x2, y2, z2)
        val d = setQuadPoint(3, x3, y3, z3)
        if (!(a && b && c && d)) return
        facePath.reset()
        facePath.moveTo(pq[0], pq[1])
        facePath.lineTo(pq[2], pq[3])
        facePath.lineTo(pq[4], pq[5])
        facePath.lineTo(pq[6], pq[7])
        facePath.close()
        fillPaint.color = color
        canvas.drawPath(facePath, fillPaint)
        if (outline) canvas.drawPath(facePath, outlinePaint)
    }

    /**
     * Caixa reta da mesa (perna ou travessa): só as laterais que olham para a câmera (de cima não se vê o fundo,
     * e o topo fica escondido embaixo do tampo).
     */
    private fun drawTableBox(canvas: Canvas, x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float, base: Int) {
        if (camE[0] > x1) quad(canvas, shade(base, 0.62f), true, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1)
        if (camE[0] < x0) quad(canvas, shade(base, 0.78f), true, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0)
        if (camE[2] > z1) quad(canvas, shade(base, 0.88f), true, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1)
        if (camE[2] < z0) quad(canvas, shade(base, 0.55f), true, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0)
    }

    /**
     * A mesa dos jogos: uma mesa de madeira de verdade, com 4 pernas, travessas, tampo grosso com tábuas e sombra
     * no chão. O tampo continua indo de -0,5 a 0,5 e a superfície de jogo é y = 0, como sempre. Desenha de baixo
     * para cima (sombra, pernas de trás, travessas, pernas da frente, lateral do tampo, tampo), então funciona de
     * qualquer lado que a câmera olhe.
     */
    private fun drawGameTable(canvas: Canvas) {
        val h = TABLE_HALF
        val th = TABLE_TH
        val legY = -TABLE_LEG
        // Sombra suave no chão (três camadas, cada uma menor e mais escura).
        val sh = floatArrayOf(0.64f, 0.58f, 0.52f)
        val sa = intArrayOf(18, 20, 24)
        for (k in 0 until 3) {
            val e = sh[k]
            quad(canvas, Color.argb(sa[k], 0, 0, 0), false, -e, legY + 0.002f, -e, e, legY + 0.002f, -e, e, legY + 0.002f, e, -e, legY + 0.002f, e)
        }
        // Pernas: as duas mais longe da câmera antes das travessas, as duas mais perto depois.
        val lo = h - 0.105f
        val hi = h - 0.03f
        val legColor = Color.rgb(112, 78, 48)
        val railColor = Color.rgb(98, 68, 42)
        for (k in 0 until 4) {
            val sx = if ((k and 1) == 0) -1f else 1f
            val sz = if ((k and 2) == 0) -1f else 1f
            val dx = sx * (lo + hi) / 2f - camE[0]
            val dy = (legY - th) / 2f - camE[1]
            val dz = sz * (lo + hi) / 2f - camE[2]
            tblLegD[k] = dx * dx + dy * dy + dz * dz
            tblLegO[k] = k
        }
        for (a in 1 until 4) {                       // do mais longe para o mais perto
            val v = tblLegO[a]
            var b = a - 1
            while (b >= 0 && tblLegD[tblLegO[b]] < tblLegD[v]) {
                tblLegO[b + 1] = tblLegO[b]
                b--
            }
            tblLegO[b + 1] = v
        }
        for (n in 0 until 4) {
            if (n == 2) {
                // Travessas (a moldura embaixo do tampo): duas ao longo de x e duas ao longo de z.
                for (s in 0..1) {
                    val z0 = if (s == 0) -hi else hi - 0.03f
                    val x0 = if (s == 0) -hi else hi - 0.03f
                    drawTableBox(canvas, -lo, lo, -0.16f, -th, z0, z0 + 0.03f, railColor)
                    drawTableBox(canvas, x0, x0 + 0.03f, -0.16f, -th, -lo, lo, railColor)
                }
            }
            val k = tblLegO[n]
            val sx = if ((k and 1) == 0) -1f else 1f
            val sz = if ((k and 2) == 0) -1f else 1f
            val x0 = if (sx > 0f) lo else -hi
            val z0 = if (sz > 0f) lo else -hi
            drawTableBox(canvas, x0, x0 + (hi - lo), legY, -th, z0, z0 + (hi - lo), legColor)
        }
        // Lateral do tampo (madeira mais escura, com uma faixa clara em cima no canto arredondado).
        val side = Color.rgb(150, 106, 64)
        val bd = 0.014f
        if (camE[0] > h) {
            quad(canvas, shade(side, 0.95f), true, h, 0f, h, h, 0f, -h, h, -th, -h, h, -th, h)
            quad(canvas, shade(side, 1.16f), false, h, 0f, h, h, 0f, -h, h, -bd, -h, h, -bd, h)
        }
        if (camE[0] < -h) {
            quad(canvas, shade(side, 0.75f), true, -h, 0f, -h, -h, 0f, h, -h, -th, h, -h, -th, -h)
            quad(canvas, shade(side, 0.92f), false, -h, 0f, -h, -h, 0f, h, -h, -bd, h, -h, -bd, -h)
        }
        if (camE[2] > h) {
            quad(canvas, shade(side, 0.78f), true, -h, 0f, h, h, 0f, h, h, -th, h, -h, -th, h)
            quad(canvas, shade(side, 0.95f), false, -h, 0f, h, h, 0f, h, h, -bd, h, -h, -bd, h)
        }
        if (camE[2] < -h) {
            quad(canvas, shade(side, 0.88f), true, h, 0f, -h, -h, 0f, -h, -h, -th, -h, h, -th, -h)
            quad(canvas, shade(side, 1.08f), false, h, 0f, -h, -h, 0f, -h, -h, -bd, -h, h, -bd, -h)
        }
        // Tampo: 5 tábuas de tons um pouco diferentes, com as emendas e o veio da madeira.
        val top = Color.rgb(190, 146, 94)
        for (p in 0 until 5) {
            val z0 = -h + p * 0.2f
            quad(canvas, shade(top, TABLE_PLANK[p]), false, -h, 0f, z0, h, 0f, z0, h, 0f, z0 + 0.2f, -h, 0f, z0 + 0.2f)
        }
        for (p in 0 until 5) {
            if (p > 0) drawTableLine(canvas, -h + p * 0.2f, tblSeamPaint)           // emenda entre tábuas
            drawTableLine(canvas, -h + p * 0.2f + 0.06f, tblGrainPaint)             // veio
            drawTableLine(canvas, -h + p * 0.2f + 0.14f, tblGrainPaint)
        }
        // Borda do tampo.
        for (k in 0 until 4) {
            val ax = if (k == 0 || k == 3) -h else h
            val az = if (k < 2) -h else h
            val k2 = (k + 1) and 3
            val bx = if (k2 == 0 || k2 == 3) -h else h
            val bz = if (k2 < 2) -h else h
            if (gameProject(ax, 0f, az, sp) > 0f) {
                val px = sp[0]
                val py = sp[1]
                if (gameProject(bx, 0f, bz, sp) > 0f) canvas.drawLine(px, py, sp[0], sp[1], outlinePaint)
            }
        }
        // Marca amarela num canto: mostra de que lado você está olhando.
        val zc = gameProject(-h + 0.07f, 0f, h - 0.07f, sp)
        if (zc > 0f) {
            fillPaint.color = Color.rgb(255, 214, 64)
            canvas.drawCircle(sp[0], sp[1], max(vpF / zc * 0.03f, 3f), fillPaint)
        }
    }

    /** Linha no tampo (de uma ponta à outra em x) na posição z: emenda ou veio da madeira. */
    private fun drawTableLine(canvas: Canvas, z: Float, paint: Paint) {
        if (gameProject(-TABLE_HALF, 0f, z, sp) <= 0f) return
        val ax = sp[0]
        val ay = sp[1]
        if (gameProject(TABLE_HALF, 0f, z, sp) > 0f) canvas.drawLine(ax, ay, sp[0], sp[1], paint)
    }

    private fun drawGameBox(canvas: Canvas, i: Int) {
        val x0 = gCX[i] - gSX[i] / 2f
        val x1 = gCX[i] + gSX[i] / 2f
        val z0 = gCZ[i] - gSZ[i] / 2f
        val z1 = gCZ[i] + gSZ[i] / 2f
        val y0 = gBY[i]
        val y1 = y0 + GAME_BH
        val base = gColors[i]
        // Só as faces que olham para a câmera. Luz vem de cima, da esquerda e de frente.
        if (camE[0] > x1) quad(canvas, shade(base, 0.55f), true, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1)
        if (camE[0] < x0) quad(canvas, shade(base, 0.70f), true, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0)
        if (camE[2] > z1) quad(canvas, shade(base, 0.78f), true, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1)
        if (camE[2] < z0) quad(canvas, shade(base, 0.50f), true, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0)
        if (camE[1] > y1) {
            quad(canvas, shade(base, 0.98f), true, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0)
            if (grabbed == GAME_BLOCK && gameHeld == i) {
                canvas.drawPath(facePath, pressRingPaint)
            } else if (gTouch[i]) {
                fillPaint.color = Color.argb(70, 255, 255, 255)
                canvas.drawPath(facePath, fillPaint)
            }
        }
    }

    /** Desenha mesa, sombras, blocos, placar e o botão de reiniciar dentro do menu do jogo. */
    private fun drawGame(canvas: Canvas) {
        val bw = hudW()
        rect.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        canvas.save()
        canvas.clipRect(rect)

        drawGameTable(canvas)

        // Sombras no tampo da mesa (blocos no ar) e a marca amarela de onde o bloco segurado vai cair.
        for (i in 0 until GAME_BLOCKS) {
            val held = grabbed == GAME_BLOCK && gameHeld == i
            if (gBY[i] > 0.02f || held) {
                val x0 = gCX[i] - gSX[i] / 2f
                val x1 = gCX[i] + gSX[i] / 2f
                val z0 = gCZ[i] - gSZ[i] / 2f
                val z1 = gCZ[i] + gSZ[i] / 2f
                quad(canvas, Color.argb(80, 0, 0, 0), false, x0, 0.002f, z0, x1, 0.002f, z0, x1, 0.002f, z1, x0, 0.002f, z1)
            }
        }
        if (grabbed == GAME_BLOCK && gameHeld >= 0) {
            val h = gameHeld
            val ly = gameLandingY(h) + 0.003f
            val x0 = gCX[h] - gSX[h] / 2f
            val x1 = gCX[h] + gSX[h] / 2f
            val z0 = gCZ[h] - gSZ[h] / 2f
            val z1 = gCZ[h] + gSZ[h] / 2f
            quad(canvas, Color.argb(120, 255, 235, 59), false, x0, ly, z0, x1, ly, z0, x1, ly, z1, x0, ly, z1)
            canvas.drawPath(facePath, pinchPaint)
        }

        // Blocos: dos mais longe para os mais perto da câmera.
        for (k in 0 until GAME_BLOCKS) gDraw[k] = k
        for (a in 1 until GAME_BLOCKS) {
            val v = gDraw[a]
            var b = a - 1
            while (b >= 0 && gDepth[gDraw[b]] < gDepth[v]) {
                gDraw[b + 1] = gDraw[b]
                b--
            }
            gDraw[b + 1] = v
        }
        for (k in 0 until GAME_BLOCKS) {
            val i = gDraw[k]
            if (gDepth[i] > 0f) drawGameBox(canvas, i)
        }
        canvas.restore()

        // Placar.
        textPaint.textSize = bw * 0.055f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.WHITE
        val label = if (gameTower >= GAME_BLOCKS) "Torre completa!" else "Torre: $gameTower/$GAME_BLOCKS"
        canvas.drawText(label, hudX(), hudY1(), textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Recorde: $gameBest", resetCX - resetR * 1.5f, hudY1(), textPaint)
        textPaint.textSize = bw * 0.034f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.argb(190, 255, 255, 255)
        canvas.drawText("Pinça num bloco para pegar e soltar", hudX(), hudY2(), textPaint)
        textPaint.color = Color.WHITE

        // Botão de reiniciar (círculo com uma seta).
        fillPaint.color = when {
            grabbed == GAME_RESET -> Color.YELLOW
            resetTouch -> Color.WHITE
            else -> Color.argb(210, 235, 235, 235)
        }
        canvas.drawCircle(resetCX, resetCY, resetR, fillPaint)
        val rr = resetR * 0.5f
        arrowPaint.strokeWidth = max(resetR * 0.18f, 2f)
        rect.set(resetCX - rr, resetCY - rr, resetCX + rr, resetCY + rr)
        canvas.drawArc(rect, -45f, 270f, false, arrowPaint)
        // Ponta da seta no fim do arco (ângulo 225 graus, sentido horário).
        val ex = resetCX - rr * 0.7071f
        val ey = resetCY - rr * 0.7071f
        val tx = 0.7071f    // direção do arco nesse ponto
        val ty = -0.7071f
        val nx = -0.7071f   // para fora do círculo
        val ny = -0.7071f
        arrowPath.reset()
        arrowPath.moveTo(ex + tx * resetR * 0.45f, ey + ty * resetR * 0.45f)
        arrowPath.lineTo(ex + nx * resetR * 0.3f, ey + ny * resetR * 0.3f)
        arrowPath.lineTo(ex - nx * resetR * 0.3f, ey - ny * resetR * 0.3f)
        arrowPath.close()
        fillPaint.color = Color.rgb(40, 40, 40)
        canvas.drawPath(arrowPath, fillPaint)
    }

    /** Botão de voltar (canto de cima à esquerda dos jogos de mesa): círculo claro com uma setinha. */
    private fun drawTableBack(canvas: Canvas) {
        fillPaint.color = when {
            grabbed == TABLE_BACK -> Color.YELLOW
            backTouch -> Color.WHITE
            else -> Color.argb(215, 235, 235, 235)
        }
        canvas.drawCircle(backCX, backCY, backR, fillPaint)
        canvas.drawCircle(backCX, backCY, backR, glassRingPaint)
        val k = backR * 0.34f
        arrowPaint.strokeWidth = max(backR * 0.2f, 2f)
        canvas.drawLine(backCX + k * 0.5f, backCY - k, backCX - k * 0.5f, backCY, arrowPaint)
        canvas.drawLine(backCX - k * 0.5f, backCY, backCX + k * 0.5f, backCY + k, arrowPaint)
    }

    /** Controle de videogame (ícone de Jogos). */
    private fun glyphPad(canvas: Canvas, cx: Float, cy: Float, r: Float, hole: Int) {
        val w = r * 0.66f
        val h = r * 0.40f
        fillPaint.color = Color.WHITE
        rect.set(cx - w, cy - h, cx + w, cy + h)
        canvas.drawRoundRect(rect, h * 0.9f, h * 0.9f, fillPaint)
        fillPaint.color = hole
        val a = h * 0.16f
        val l = h * 0.52f
        val px = cx - w * 0.50f
        rect.set(px - l, cy - a, px + l, cy + a)
        canvas.drawRect(rect, fillPaint)
        rect.set(px - a, cy - l, px + a, cy + l)
        canvas.drawRect(rect, fillPaint)
        canvas.drawCircle(cx + w * 0.36f, cy - h * 0.24f, h * 0.20f, fillPaint)
        canvas.drawCircle(cx + w * 0.62f, cy + h * 0.20f, h * 0.20f, fillPaint)
    }

    /** Janela "Jogos": um cartão para cada jogo instalado (ou aviso de que não está instalado). */
    private fun drawGamesPanel(canvas: Canvas) {
        val bw = panelW
        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.textSize = bw * 0.062f
        canvas.drawText("Jogos", panelLeft + bw * 0.05f, panelTop + panelH * 0.20f, thinPaint)
        val radius = gap * 1.2f
        for (g in 0 until gameCount) {
            val ok = appGameBuiltIn[g] || appGameIntent[g] != null
            rect.set(tileL[g], tileT, tileL[g] + tileW, tileT + tileH)
            fillPaint.color = if (ok) Color.argb(120, 80, 110, 160) else Color.argb(80, 110, 116, 130)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            if (tileTouch[g]) {
                fillPaint.color = Color.argb(60, 255, 255, 255)
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
            }
            if (grabbed == APP_TILE && tileHeld == g) {
                canvas.drawRoundRect(rect, radius, radius, pressRingPaint)
            } else {
                canvas.drawRoundRect(rect, radius, radius, glassRingPaint)
            }
            val cx = tileL[g] + tileW / 2f
            if (appGameMenu[g] == SHOOT_MENU) {
                drawPistolPreview(canvas, cx, tileT + tileH * 0.37f, tileH * 0.075f, 0.6f, 0.32f)
            } else if (appGameMenu[g] == PHYS_MENU) {
                drawPhysPreview(canvas, cx, tileT + tileH * 0.37f, tileH * 0.13f)
            } else if (appGameMenu[g] == DUMMY_MENU) {
                drawDummyPreview(canvas, cx, tileT + tileH * 0.36f, tileH * 0.05f)
            } else if (appGameMenu[g] == ROBOT_MENU) {
                drawRobotPreview(canvas, cx, tileT + tileH * 0.40f, tileH * 0.115f)
            } else if (appGameBuiltIn[g]) {
                glyphCube(canvas, cx, tileT + tileH * 0.36f, tileH * 0.34f)
            } else {
                glyphPad(canvas, cx, tileT + tileH * 0.36f, tileH * 0.34f, Color.rgb(66, 88, 130))
            }
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.textSize = bw * 0.042f
            canvas.drawText(appGameNames[g], cx, tileT + tileH * 0.76f, thinPaint)
            thinPaint.textSize = bw * 0.031f
            thinPaint.color = Color.argb(200, 255, 255, 255)
            val status = if (appGameMenu[g] == SHOOT_MENU || appGameMenu[g] == PHYS_MENU || appGameMenu[g] == ROBOT_MENU || appGameMenu[g] == DUMMY_MENU) "Teste" else if (appGameBuiltIn[g]) "Jogar" else if (ok) "Abrir" else "Não instalado"
            canvas.drawText(status, cx, tileT + tileH * 0.92f, thinPaint)
            thinPaint.color = Color.WHITE
        }
    }

    /** Desenho do cartão "Física": um quadrado inclinado e um disco, lado a lado. s = tamanho de referência. */
    private fun drawPhysPreview(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val sx = cx - s * 0.95f
        val sy = cy + s * 0.1f
        canvas.save()
        canvas.rotate(16f, sx, sy)
        rect.set(sx - s * 0.8f, sy - s * 0.8f, sx + s * 0.8f, sy + s * 0.8f)
        fillPaint.color = Color.rgb(239, 83, 80)
        canvas.drawRoundRect(rect, s * 0.14f, s * 0.14f, fillPaint)
        canvas.restore()
        fillPaint.color = Color.rgb(66, 165, 245)
        canvas.drawCircle(cx + s * 0.95f, cy - s * 0.05f, s * 0.85f, fillPaint)
        fillPaint.color = Color.argb(70, 255, 255, 255)
        canvas.drawCircle(cx + s * 0.8f, cy - s * 0.25f, s * 0.45f, fillPaint)
    }

    /**
     * Vê se a mão está totalmente fechada e guarda onde e para que lado a pistola deve ficar, em 3D.
     * xs/ys/zs: os 21 pontos da mão (x e y em pixels da imagem; z na mesma escala, negativo = mais perto).
     *
     * A profundidade (z) do MediaPipe é a parte menos confiável. Por isso o giro da pistola vem sobretudo do que
     * aparece na tela: quanto o eixo do cano ou a linha dos nós dos dedos encurtam (a "perspectiva") diz o quanto
     * eles apontam para dentro ou para fora da tela. O z só decide o SINAL (para longe ou para perto), e só
     * muda com evidência forte e repetida. Assim, apontar o punho para a frente não faz a pistola tremer.
     */
    private fun updateGunHand(h: Int, xs: FloatArray, ys: FloatArray, zs: FloatArray) {
        // Medidas na tela: eixo da palma (pulso -> nó do médio) e linha dos nós dos dedos (mindinho -> indicador).
        val lx = xs[MIDDLE_MCP] - xs[WRIST]
        val ly = ys[MIDDLE_MCP] - ys[WRIST]
        val wx = xs[5] - xs[17]
        val wy = ys[5] - ys[17]
        val l2 = hypot(lx, ly)
        val w2 = hypot(wx, wy)
        // Tamanho verdadeiro da palma em pixels: o maior entre o comprimento e a largura corrigida. Sobe rápido
        // e desce devagar, então não encolhe quando a mão aponta para a câmera.
        val tNow = max(l2, w2 * 1.3f)
        val wasOn = gunOn[h]
        if (tNow < 8f) {
            gunOn[h] = false
            gunCnt[h] = 0
            return
        }
        if (!wasOn || gunHS[h] <= 0f) {
            gunHS[h] = tNow
        } else {
            gunHS[h] += (tNow - gunHS[h]) * (if (tNow > gunHS[h]) 0.6f else 0.03f)
        }
        val t = gunHS[h]

        // Palma fechada: as 4 pontas dos dedos perto do centro da palma (e na mesma profundidade do nó do dedo).
        val ox = (xs[0] + xs[5] + xs[9] + xs[13] + xs[17]) / 5f
        val oy = (ys[0] + ys[5] + ys[9] + ys[13] + ys[17]) / 5f
        var curled = 0
        var dzSum = 0f
        for (f in 1..4) {
            val mcp = 1 + f * 4
            val tip = mcp + 3
            if (hypot(xs[tip] - ox, ys[tip] - oy) / t < 0.78f) curled++
            dzSum += zs[tip] - zs[mcp]
        }
        // Dedos esticados para a câmera (ou para longe) também ficam "perto" da palma na imagem. A diferença de
        // profundidade média entre as pontas e os nós separa os dois casos, mesmo com o z um pouco ruidoso.
        val fist = curled >= 4 && abs(dzSum / 4f) / t < 0.5f
        if (fist) {
            if (gunCnt[h] < 0) gunCnt[h] = 0
            gunCnt[h] = min(gunCnt[h] + 1, 20)
        } else {
            if (gunCnt[h] > 0) gunCnt[h] = 0
            gunCnt[h] = max(gunCnt[h] - 1, -20)
        }
        if (gunCnt[h] >= GUN_ON_FRAMES) gunOn[h] = true else if (gunCnt[h] <= -GUN_OFF_FRAMES) gunOn[h] = false

        // Sinais (para longe ou para perto da câmera), com histerese.
        val dza = zs[MIDDLE_MCP] - zs[WRIST]
        val dzb = zs[5] - zs[17]
        if (!wasOn) {
            gunSa[h] = if (dza < -0.2f * t) -1f else 1f
            gunSb[h] = if (dzb < -0.1f * t) -1f else 1f
            gunFa[h] = 0
            gunFb[h] = 0
        } else {
            if (gunSa[h] > 0f) {
                if (dza < -0.30f * t) gunFa[h]++ else gunFa[h] = 0
                if (gunFa[h] >= 3) { gunSa[h] = -1f; gunFa[h] = 0 }
            } else {
                if (dza > 0.12f * t) gunFa[h]++ else gunFa[h] = 0
                if (gunFa[h] >= 3) { gunSa[h] = 1f; gunFa[h] = 0 }
            }
            if (gunSb[h] > 0f) {
                if (dzb < -0.20f * t) gunFb[h]++ else gunFb[h] = 0
                if (gunFb[h] >= 3) { gunSb[h] = -1f; gunFb[h] = 0 }
            } else {
                if (dzb > 0.20f * t) gunFb[h]++ else gunFb[h] = 0
                if (gunFb[h] >= 3) { gunSb[h] = 1f; gunFb[h] = 0 }
            }
        }

        // Eixo do cano: a parte que aparece na tela vem da imagem; a parte de profundidade, da "perspectiva".
        // Folga de 10%: mãos têm proporções diferentes, e um eixo quase de frente para a tela não deve inclinar à toa.
        val aXY = min(1f, (l2 / t) / 0.9f)
        var ax = 0f
        var ay = 0f
        if (l2 > 1e-3f) {
            ax = lx / l2 * aXY
            ay = ly / l2 * aXY
        }
        val az = gunSa[h] * sqrt(max(0f, 1f - aXY * aXY))
        // Eixo "para cima" da pistola (lado do polegar), do mesmo jeito.
        val bXY = min(1f, (w2 * 1.3f / t) / 0.9f)
        var bx = 0f
        var by = 0f
        if (w2 > 1e-3f) {
            bx = wx / w2 * bXY
            by = wy / w2 * bXY
        }
        var bz = gunSb[h] * sqrt(max(0f, 1f - bXY * bXY))
        // Os dois eixos precisam ficar em ângulo reto.
        val an = sqrt(ax * ax + ay * ay + az * az)
        ax /= an
        ay /= an
        val azn = az / an
        val pr = bx * ax + by * ay + bz * azn
        bx -= pr * ax
        by -= pr * ay
        bz -= pr * azn
        val bn = sqrt(bx * bx + by * by + bz * bz)
        val haveB = bn > 1e-3f
        if (haveB) {
            bx /= bn
            by /= bn
            bz /= bn
        }

        // Suaviza. Quando o eixo está muito de ponta para a câmera, o que se vê é pouco e mais instável: suaviza mais.
        var k = if (wasOn) 0.5f else 1f
        if (aXY < 0.35f || bXY < 0.35f) k *= 0.5f
        gunX[h] += (ox - gunX[h]) * (if (wasOn) 0.5f else 1f)
        gunY[h] += (oy - gunY[h]) * (if (wasOn) 0.5f else 1f)
        var sax = gunAX[h] + (ax - gunAX[h]) * k
        var say = gunAY[h] + (ay - gunAY[h]) * k
        var saz = gunAZ[h] + (azn - gunAZ[h]) * k
        val sn = sqrt(sax * sax + say * say + saz * saz)
        if (sn > 1e-4f) {
            sax /= sn
            say /= sn
            saz /= sn
        } else {
            sax = ax
            say = ay
            saz = azn
        }
        var sbx = if (haveB) gunBX[h] + (bx - gunBX[h]) * k else gunBX[h]
        var sby = if (haveB) gunBY[h] + (by - gunBY[h]) * k else gunBY[h]
        var sbz = if (haveB) gunBZ[h] + (bz - gunBZ[h]) * k else gunBZ[h]
        val d = sbx * sax + sby * say + sbz * saz
        sbx -= d * sax
        sby -= d * say
        sbz -= d * saz
        val sbn = sqrt(sbx * sbx + sby * sby + sbz * sbz)
        if (sbn > 1e-4f) {
            sbx /= sbn
            sby /= sbn
            sbz /= sbn
        } else {
            sbx = bx
            sby = by
            sbz = bz
        }
        gunAX[h] = sax
        gunAY[h] = say
        gunAZ[h] = saz
        gunBX[h] = sbx
        gunBY[h] = sby
        gunBZ[h] = sbz
    }

    /** Desenha a pistola 3D na mão h (as posições estão em pixels da imagem; aqui vira pixels da tela). */
    private fun drawPistol(canvas: Canvas, h: Int, scale: Float, ox: Float, oy: Float) {
        val hs = gunHS[h] * scale
        if (hs < 6f) return
        drawPistol3D(
            canvas, gunX[h] * scale + ox, gunY[h] * scale + oy,
            gunAX[h], gunAY[h], gunAZ[h], gunBX[h], gunBY[h], gunBZ[h], hs * 0.2f
        )
    }

    /** Pistola girando devagar (para a vitrine nos menus). yaw e pitch em radianos. */
    private fun drawPistolPreview(canvas: Canvas, cx: Float, cy: Float, s: Float, yaw: Float, pitch: Float) {
        val cyw = cos(yaw)
        val syw = sin(yaw)
        val cp = cos(pitch)
        val sp2 = sin(pitch)
        drawPistol3D(canvas, cx - 2f * s * cyw, cy + 2f * s * syw * sp2, cyw, syw * sp2, -syw * cp, 0f, -cp, -sp2, s)
    }

    /** Monta os triângulos da pistola a partir do texto em GUN_MODEL (uma vez só). */
    private fun buildGunMesh() {
        gunFaceCount = 0
        try {
            val bytes = Base64.decode(GUN_MODEL, Base64.DEFAULT)
            val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val n = min(bb.short.toInt() and 0xFFFF, GUN_MAX_FACES)
            for (f in 0 until n) {
                val o = f * 9
                for (k in 0 until 9) gunLV[o + k] = bb.short / 1000f
                val r = bb.get().toInt() and 0xFF
                val g = bb.get().toInt() and 0xFF
                val b = bb.get().toInt() and 0xFF
                gunLC[f] = Color.rgb(r, g, b)
                // Normal do triângulo (para fora), pelo produto vetorial.
                val e1x = gunLV[o + 3] - gunLV[o]
                val e1y = gunLV[o + 4] - gunLV[o + 1]
                val e1z = gunLV[o + 5] - gunLV[o + 2]
                val e2x = gunLV[o + 6] - gunLV[o]
                val e2y = gunLV[o + 7] - gunLV[o + 1]
                val e2z = gunLV[o + 8] - gunLV[o + 2]
                var nx = e1y * e2z - e1z * e2y
                var ny = e1z * e2x - e1x * e2z
                var nz = e1x * e2y - e1y * e2x
                val nl = sqrt(nx * nx + ny * ny + nz * nz)
                if (nl > 1e-9f) {
                    nx /= nl
                    ny /= nl
                    nz /= nl
                }
                gunLN[f * 3] = nx
                gunLN[f * 3 + 1] = ny
                gunLN[f * 3 + 2] = nz
            }
            var mnx = 1e9f
            var mxx = -1e9f
            var mny = 1e9f
            var mxy = -1e9f
            var mnz = 1e9f
            var mxz = -1e9f
            for (f in 0 until n) {
                for (k in 0 until 3) {
                    val vx = gunLV[f * 9 + k * 3]
                    val vy = gunLV[f * 9 + k * 3 + 1]
                    val vz = gunLV[f * 9 + k * 3 + 2]
                    if (vx < mnx) mnx = vx
                    if (vx > mxx) mxx = vx
                    if (vy < mny) mny = vy
                    if (vy > mxy) mxy = vy
                    if (vz < mnz) mnz = vz
                    if (vz > mxz) mxz = vz
                }
            }
            gunBox[0] = mnx
            gunBox[1] = mxx
            gunBox[2] = mny
            gunBox[3] = mxy
            gunBox[4] = mnz
            gunBox[5] = mxz
            gunFaceCount = n
        } catch (e: Exception) {
            gunFaceCount = 0
        }
    }

    /**
     * Desenha a pistola em 3D. (cx, cy) = onde fica o meio do cabo na tela; (ax, ay, az) = para onde aponta o cano;
     * (bx, by, bz) = para cima da pistola; os dois em pixels da imagem, com z positivo = para longe da câmera.
     * s = tamanho de um bloco em pixels. Só os triângulos virados para a câmera são desenhados, de trás para frente.
     */
    private fun drawPistol3D(canvas: Canvas, cx: Float, cy: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, s: Float) {
        if (gunFaceCount == 0) buildGunMesh()
        if (gunFaceCount == 0) return
        // Terceiro eixo (de lado) = produto vetorial.
        val sx = ay * bz - az * by
        val sy = az * bx - ax * bz
        val sz = ax * by - ay * bx
        var n = 0
        for (q in 0 until gunFaceCount) {
            val nx = gunLN[q * 3]
            val ny = gunLN[q * 3 + 1]
            val nz = gunLN[q * 3 + 2]
            val wnx = ax * nx + bx * ny + sx * nz
            val wny = ay * nx + by * ny + sy * nz
            val wnz = az * nx + bz * ny + sz * nz
            if (wnz >= 0f) continue                       // esse triângulo olha para longe da câmera
            var zsum = 0f
            val o = q * 9
            for (k in 0 until 3) {
                val lx = gunLV[o + k * 3]
                val ly = gunLV[o + k * 3 + 1]
                val lz = gunLV[o + k * 3 + 2]
                gunWV[o + k * 3] = cx + (ax * lx + bx * ly + sx * lz) * s
                gunWV[o + k * 3 + 1] = cy + (ay * lx + by * ly + sy * lz) * s
                val zz = (az * lx + bz * ly + sz * lz) * s
                gunWV[o + k * 3 + 2] = zz
                zsum += zz
            }
            gunWZ[q] = zsum / 3f
            // Luz vinda de cima, da esquerda e de frente (da câmera).
            val dot = -(wnx * 0.35f + wny * 0.55f + wnz * 0.75f) / 0.99f
            gunWS[q] = 0.55f + 0.5f * max(0f, dot)
            gunOrd[n++] = q
        }
        // De trás (z grande) para frente (z pequeno).
        for (a in 1 until n) {
            val v = gunOrd[a]
            var b = a - 1
            while (b >= 0 && gunWZ[gunOrd[b]] < gunWZ[v]) {
                gunOrd[b + 1] = gunOrd[b]
                b--
            }
            gunOrd[b + 1] = v
        }
        gunPaint.strokeWidth = max(1f, s * 0.05f)
        for (i in 0 until n) {
            val q = gunOrd[i]
            val o = q * 9
            facePath.reset()
            facePath.moveTo(gunWV[o], gunWV[o + 1])
            facePath.lineTo(gunWV[o + 3], gunWV[o + 4])
            facePath.lineTo(gunWV[o + 6], gunWV[o + 7])
            facePath.close()
            val c = shade(gunLC[q], gunWS[q])
            fillPaint.color = c
            canvas.drawPath(facePath, fillPaint)
            gunPaint.color = c                       // contorno da mesma cor: tapa as frestinhas entre triângulos
            canvas.drawPath(facePath, gunPaint)
        }
    }

    /** Zera o jogo de tiro: a pistola volta ao meio da mesa. Roda sempre que o Tiro não está aberto. */
    private fun resetShoot() {
        gunHeld = -1
        gunTX = 0f
        gunTZ = GUN_HOME_Z
        gunTY = 0f
        gunTYaw = GUN_TABLE_YAW
        gunHover = false
        shootLastMs = 0L
        for (h in 0 until MAX_HANDS) {
            gunWasOn[h] = false
            gunCloseAt[h] = 0L
        }
    }

    /**
     * Um passo do jogo de tiro: mexe a câmera da mesa, deixa a pistola cair se foi largada e vê se alguma mão
     * fechou em cima da pistola da mesa (para pegá-la) ou está aberta em cima dela (para o anel amarelo).
     */
    private fun stepShoot(iw: Float, ih: Float, seenHands: Int) {
        val now = SystemClock.uptimeMillis()
        val dt = if (shootLastMs == 0L) 0.016f else ((now - shootLastMs) / 1000f).coerceIn(0.001f, 0.05f)
        shootLastMs = now
        updateGameCamera(dt, iw, ih)

        // Largou: a mão que segurava abriu (ou saiu da imagem). A pistola cai na mesa, onde a mão estava.
        if (gunHeld >= 0 && (gunHeld >= seenHands || !gunOn[gunHeld])) {
            val hh = gunHeld
            gunHeld = -1
            var dropX = 0f
            var dropZ = GUN_HOME_Z
            if (gameRayPlane(layoutX(gunX[hh]), layoutY(gunY[hh]), 0f, hit2)) {
                dropX = hit2[0]
                dropZ = hit2[1]
            }
            gunTX = dropX.coerceIn(-GUN_EDGE, GUN_EDGE)
            gunTZ = dropZ.coerceIn(-GUN_EDGE, GUN_EDGE)
            gunTY = GUN_DROP_Y
        }
        // Cai até o tampo da mesa.
        if (gunTY > 0f) {
            gunTY += (0f - gunTY) * min(1f, 12f * dt)
            if (gunTY < 0.004f) gunTY = 0f
        }

        // Quem acabou de fechar a mão: guarda a hora.
        for (h in 0 until MAX_HANDS) {
            if (gunOn[h] && !gunWasOn[h]) gunCloseAt[h] = now
            gunWasOn[h] = gunOn[h]
        }

        gunHover = false
        gunRadius = 0f
        if (gunHeld >= 0) return
        // Onde a pistola da mesa aparece na tela, e o tamanho dela.
        val zc = gameProject(gunTX, gunTY, gunTZ, sp)
        if (zc <= 0f) return
        val px = sp[0]
        val py = sp[1]
        gunRadius = GUN_TABLE_LEN * 0.5f * vpF / zc
        for (h in 0 until min(seenHands, MAX_HANDS)) {
            val d = hypot(layoutX(gunX[h]) - px, layoutY(gunY[h]) - py)
            if (d > gunRadius + gunHS[h] * GUN_PALM_REACH / dScale) continue
            if (gunOn[h]) {
                // Mão fechada em cima da pistola (fechou agora há pouco): pegou.
                if (now - gunCloseAt[h] <= GUN_GRAB_MS) {
                    gunHeld = h
                    gunHover = false
                    return
                }
            } else {
                gunHover = true
            }
        }
    }

    /**
     * Desenha a pistola deitada de lado na mesa, em perspectiva (a câmera da mesa), com sombra no tampo.
     * O modelo tem x = cano, y = cima, z = lado; aqui o lado z fica para cima e o modelo gira em torno da vertical.
     */
    private fun drawPistolOnTable(canvas: Canvas) {
        if (gunFaceCount == 0) buildGunMesh()
        if (gunFaceCount == 0) return
        val sc = GUN_TABLE_LEN / max(gunBox[1] - gunBox[0], 0.001f)
        val mx = (gunBox[0] + gunBox[1]) / 2f
        val my = (gunBox[2] + gunBox[3]) / 2f
        val cg = cos(gunTYaw)
        val sg = sin(gunTYaw)
        // Os pontos no mundo da mesa.
        for (q in 0 until gunFaceCount) {
            val o = q * 9
            for (k in 0 until 3) {
                val lx = gunLV[o + k * 3] - mx
                val ly = gunLV[o + k * 3 + 1] - my
                val lz = gunLV[o + k * 3 + 2] - gunBox[4]
                gunTW[o + k * 3] = gunTX + (lx * cg - ly * sg) * sc
                gunTW[o + k * 3 + 1] = gunTY + lz * sc + 0.002f
                gunTW[o + k * 3 + 2] = gunTZ + (-lx * sg - ly * cg) * sc
            }
        }

        // Sombra no tampo: numa camada só, para não escurecer duas vezes onde os triângulos se sobrepõem.
        val shadowA = (120f * (1f - min(1f, gunTY / 0.4f))).toInt()
        if (shadowA > 4) {
            canvas.saveLayerAlpha(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, shadowA)
            fillPaint.color = Color.BLACK
            for (q in 0 until gunFaceCount) {
                val o = q * 9
                var ok = true
                for (k in 0 until 3) {
                    if (gameProject(gunTW[o + k * 3], 0.003f, gunTW[o + k * 3 + 2], sp) <= 0f) {
                        ok = false
                        break
                    }
                    pq[k * 2] = sp[0]
                    pq[k * 2 + 1] = sp[1]
                }
                if (!ok) continue
                facePath.reset()
                facePath.moveTo(pq[0], pq[1])
                facePath.lineTo(pq[2], pq[3])
                facePath.lineTo(pq[4], pq[5])
                facePath.close()
                canvas.drawPath(facePath, fillPaint)
            }
            canvas.restore()
        }

        // Só os triângulos virados para a câmera, de trás para frente.
        var n = 0
        for (q in 0 until gunFaceCount) {
            val o = q * 9
            val nx = gunLN[q * 3]
            val ny = gunLN[q * 3 + 1]
            val nz = gunLN[q * 3 + 2]
            val wnx = nx * cg - ny * sg
            val wny = nz
            val wnz = -nx * sg - ny * cg
            val cxw = (gunTW[o] + gunTW[o + 3] + gunTW[o + 6]) / 3f
            val cyw = (gunTW[o + 1] + gunTW[o + 4] + gunTW[o + 7]) / 3f
            val czw = (gunTW[o + 2] + gunTW[o + 5] + gunTW[o + 8]) / 3f
            if (wnx * (camE[0] - cxw) + wny * (camE[1] - cyw) + wnz * (camE[2] - czw) <= 0f) continue
            var zsum = 0f
            var ok = true
            for (k in 0 until 3) {
                val d = gameProject(gunTW[o + k * 3], gunTW[o + k * 3 + 1], gunTW[o + k * 3 + 2], sp)
                if (d <= 0f) {
                    ok = false
                    break
                }
                gunWV[o + k * 3] = sp[0]
                gunWV[o + k * 3 + 1] = sp[1]
                zsum += d
            }
            if (!ok) continue
            gunWZ[q] = zsum / 3f
            // Luz vinda de cima, da direita e de frente.
            gunWS[q] = 0.55f + 0.5f * max(0f, 0.35f * wnx + 0.75f * wny + 0.45f * wnz)
            gunOrd[n++] = q
        }
        for (a in 1 until n) {
            val v = gunOrd[a]
            var b = a - 1
            while (b >= 0 && gunWZ[gunOrd[b]] < gunWZ[v]) {
                gunOrd[b + 1] = gunOrd[b]
                b--
            }
            gunOrd[b + 1] = v
        }
        gunPaint.strokeWidth = max(1f, panelW * 0.003f)
        for (i in 0 until n) {
            val q = gunOrd[i]
            val o = q * 9
            facePath.reset()
            facePath.moveTo(gunWV[o], gunWV[o + 1])
            facePath.lineTo(gunWV[o + 3], gunWV[o + 4])
            facePath.lineTo(gunWV[o + 6], gunWV[o + 7])
            facePath.close()
            val c = shade(gunLC[q], gunWS[q])
            fillPaint.color = c
            canvas.drawPath(facePath, fillPaint)
            gunPaint.color = c                       // contorno da mesma cor: tapa as frestinhas entre triângulos
            canvas.drawPath(facePath, gunPaint)
        }
    }

    /** Janela do jogo de tiro: a mesa 3D com a pistola em cima, e uma dica do que fazer. */
    private fun drawShootPanel(canvas: Canvas) {
        val bw = hudW()
        rect.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        canvas.save()
        canvas.clipRect(rect)
        drawGameTable(canvas)
        if (gunHeld < 0) {
            drawPistolOnTable(canvas)
            if (gunHover) {
                // Anel amarelo no tampo em volta da pistola: a mão está no lugar, é só fechar.
                val steps = 28
                val rw = GUN_TABLE_LEN * 0.62f
                var ax = 0f
                var ay = 0f
                var have = false
                for (i in 0..steps) {
                    val a = i * TWO_PI_F / steps
                    val d = gameProject(gunTX + cos(a) * rw, 0.004f, gunTZ + sin(a) * rw, sp)
                    if (d > 0f && have) canvas.drawLine(ax, ay, sp[0], sp[1], gunRingPaint)
                    ax = sp[0]
                    ay = sp[1]
                    have = d > 0f
                }
            }
        }
        canvas.restore()

        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.color = Color.WHITE
        thinPaint.textSize = bw * 0.055f
        canvas.drawText("Tiro (teste)", hudX(), hudY1(), thinPaint)
        thinPaint.textSize = bw * 0.034f
        val tip: String
        if (gunHeld >= 0) {
            thinPaint.color = Color.rgb(160, 235, 150)
            tip = "Pistola na mão. Abra a mão para soltar."
        } else if (gunHover) {
            thinPaint.color = Color.rgb(255, 235, 120)
            tip = "Feche a mão para pegar a pistola."
        } else {
            thinPaint.color = Color.argb(200, 255, 255, 255)
            tip = "Leve a mão até a pistola e feche."
        }
        canvas.drawText(tip, hudX(), hudY2(), thinPaint)
        thinPaint.color = Color.argb(170, 255, 255, 255)
        thinPaint.textSize = bw * 0.026f
        canvas.drawText("Pistola: PSX Firearms Free, heyheythere (CC BY 4.0)", panelLeft + bw * 0.04f, panelTop + panelH - bw * 0.025f, thinPaint)
        thinPaint.color = Color.WHITE
    }

    // ---------- jogo de física (teste) ----------

    /** Volta o quadrado e o disco ao lugar e solta tudo. Roda ao abrir o menu da Física. */
    private fun resetPhys() {
        phys.reset()
        physInit = true
        physLastMs = 0L
        for (h in 0 until MAX_HANDS) {
            physHeld[h] = -1
            physWasOn[h] = false
            physCloseAt[h] = 0L
            physHandOk[h] = false
        }
        for (i in 0..1) {
            physHover[i] = false
            physOffX[i] = 0f
            physOffZ[i] = 0f
            physAngOff[i] = 0f
        }
    }

    /**
     * Leva os 21 pontos da mão h (pixels da imagem, em physLmX/Y) para a mesa (x e z, na altura PHYS_PLANE_Y).
     * Os pontos da mesa andam suavemente até o ponto novo (a detecção chega ~30 vezes por segundo, o desenho 60),
     * e a velocidade de cada ponto sai desse movimento. Devolve false se algum ponto não cai na mesa.
     */
    private fun projectPhysHand(h: Int, dt: Float): Boolean {
        val b = h * 21
        val wasOk = physHandOk[h]
        for (j in 0 until 21) {
            if (!gameRayPlane(layoutX(physLmX[b + j]), layoutY(physLmY[b + j]), PHYS_PLANE_Y, hit2)) return false
            physTgtX[j] = hit2[0]
            physTgtZ[j] = hit2[1]
        }
        val k = if (wasOk) 1f - exp(-dt * PHYS_HAND_FOLLOW) else 1f
        for (j in 0 until 21) {
            val i = b + j
            if (!wasOk) {
                physCurX[i] = physTgtX[j]
                physCurZ[i] = physTgtZ[j]
                physPrevX[i] = physCurX[i]
                physPrevZ[i] = physCurZ[i]
                physVelX[i] = 0f
                physVelZ[i] = 0f
            } else {
                physPrevX[i] = physCurX[i]
                physPrevZ[i] = physCurZ[i]
                physCurX[i] += (physTgtX[j] - physCurX[i]) * k
                physCurZ[i] += (physTgtZ[j] - physCurZ[i]) * k
                physVelX[i] += ((physCurX[i] - physPrevX[i]) / dt - physVelX[i]) * 0.5f
                physVelZ[i] += ((physCurZ[i] - physPrevZ[i]) / dt - physVelZ[i]) * 0.5f
            }
        }
        // Centro da palma (pulso e os 4 nós dos dedos), tamanho da mão e para onde ela aponta.
        var px = physCurX[b] + physCurX[b + 5] + physCurX[b + 9] + physCurX[b + 13] + physCurX[b + 17]
        var pz = physCurZ[b] + physCurZ[b + 5] + physCurZ[b + 9] + physCurZ[b + 13] + physCurZ[b + 17]
        px /= 5f
        pz /= 5f
        physPalmX[h] = px
        physPalmZ[h] = pz
        val dx = physCurX[b + MIDDLE_MCP] - physCurX[b + WRIST]
        val dz = physCurZ[b + MIDDLE_MCP] - physCurZ[b + WRIST]
        val len = hypot(dx, dz)
        physHsT[h] = len.coerceIn(PHYS_HS_MIN, PHYS_HS_MAX)
        if (len > 0.02f) {
            val a = atan2(dz, dx)
            physHandAng[h] = if (wasOk) physHandAng[h] + PhysTable.wrapAngle(a - physHandAng[h]) * 0.5f else a
        }
        return true
    }

    /** Preenche os colizores da mão (dedos e palma) para o passo curto u (0 a 1) entre o quadro anterior e o de agora. */
    private fun fillPhysColliders(u: Float) {
        var n = 0
        for (h in 0 until PHYS_HANDS) {
            if (!physHandOk[h]) continue
            val b = h * 21
            val hs = physHsT[h]
            val fr = (hs * PHYS_FINGER_R).coerceIn(0.012f, 0.06f)
            val pr = (hs * PHYS_PALM_R).coerceIn(0.03f, 0.16f)
            for (c in PHYS_COLS.indices) {
                if (n >= PhysTable.HC_MAX) break
                val def = PHYS_COLS[c]
                val a = b + def[0].toInt()
                val e = b + def[1].toInt()
                val t = def[2]
                val ax = physPrevX[a] + (physCurX[a] - physPrevX[a]) * u
                val az = physPrevZ[a] + (physCurZ[a] - physPrevZ[a]) * u
                val ex = physPrevX[e] + (physCurX[e] - physPrevX[e]) * u
                val ez = physPrevZ[e] + (physCurZ[e] - physPrevZ[e]) * u
                phys.hcX[n] = ax + (ex - ax) * t
                phys.hcZ[n] = az + (ez - az) * t
                phys.hcVX[n] = physVelX[a] + (physVelX[e] - physVelX[a]) * t
                phys.hcVZ[n] = physVelZ[a] + (physVelZ[e] - physVelZ[a]) * t
                phys.hcR[n] = if (def[3] < 0.5f) fr else pr
                phys.hcOwner[n] = h
                n++
            }
        }
        phys.hcN = n
    }

    /**
     * Um passo do jogo de física: câmera da mesa, mão -> mesa, pegar e soltar (mão fechada), e a física em
     * passos curtos (para a mão não "atravessar" os objetos quando se mexe rápido).
     */
    private fun stepPhys(iw: Float, ih: Float, seenHands: Int) {
        val now = SystemClock.uptimeMillis()
        if (!physInit) resetPhys()
        val dt = if (physLastMs == 0L) 0.016f else ((now - physLastMs) / 1000f).coerceIn(0.001f, 0.05f)
        physLastMs = now
        updateGameCamera(dt, iw, ih)

        val nh = min(seenHands, PHYS_HANDS)
        for (h in 0 until MAX_HANDS) {
            physHandOk[h] = if (h < nh) projectPhysHand(h, dt) else false
        }

        // Pegar e soltar. Pega quem fecha a mão (há pouco) com a palma em cima do objeto; abrir a mão solta.
        for (h in 0 until MAX_HANDS) {
            val fist = physHandOk[h] && gunOn[h]
            if (fist && !physWasOn[h]) physCloseAt[h] = now
            physWasOn[h] = fist
            val held = physHeld[h]
            if (held >= 0 && !fist) {
                phys.release(held)
                physHeld[h] = -1
            } else if (held < 0 && fist && now - physCloseAt[h] <= PHYS_GRAB_MS) {
                var best = -1
                var bestD = Float.MAX_VALUE
                val palmR = physHsT[h] * PHYS_PALM_R
                for (i in 0..1) {
                    if (phys.heldBy[i] >= 0) continue
                    val d = hypot(phys.x[i] - physPalmX[h], phys.z[i] - physPalmZ[h])
                    if (d <= phys.reach(i) + palmR * 0.8f && d < bestD) {
                        best = i
                        bestD = d
                    }
                }
                if (best >= 0) {
                    phys.grab(best, h)
                    physHeld[h] = best
                    physOffX[best] = (phys.x[best] - physPalmX[h]) * 0.5f
                    physOffZ[best] = (phys.z[best] - physPalmZ[h]) * 0.5f
                    physAngOff[best] = PhysTable.wrapAngle(phys.ang[best] - physHandAng[h])
                }
            }
        }

        // O que está na mão segue a palma (e vai se centralizando nela); gira junto com a mão.
        val decay = exp(-dt * PHYS_CENTER_RATE)
        for (i in 0..1) {
            val h = phys.heldBy[i]
            if (h >= 0) {
                physOffX[i] *= decay
                physOffZ[i] *= decay
                phys.holdX[i] = physPalmX[h] + physOffX[i]
                phys.holdZ[i] = physPalmZ[h] + physOffZ[i]
                phys.holdAng[i] = physHandAng[h] + physAngOff[i]
                phys.holdAngOn[i] = true
            }
            val liftTo = if (h >= 0) PHYS_LIFT else 0f
            phys.lift[i] += (liftTo - phys.lift[i]) * min(1f, dt * 12f)
        }

        // Anel amarelo: mão aberta em cima do objeto (é só fechar para pegar).
        physHover[0] = false
        physHover[1] = false
        for (h in 0 until PHYS_HANDS) {
            if (!physHandOk[h] || gunOn[h] || physHeld[h] >= 0) continue
            val palmR = physHsT[h] * PHYS_PALM_R
            for (i in 0..1) {
                if (phys.heldBy[i] >= 0) continue
                val d = hypot(phys.x[i] - physPalmX[h], phys.z[i] - physPalmZ[h])
                if (d <= phys.reach(i) + palmR * 0.8f) physHover[i] = true
            }
        }

        // A física, em passos curtos.
        val n = ((dt / PHYS_SUBSTEP) + 0.999f).toInt().coerceIn(1, 8)
        val sdt = dt / n
        for (s in 1..n) {
            fillPhysColliders(s.toFloat() / n)
            phys.substep(sdt)
        }
    }

    /** Ponto k do contorno do corpo i no tampo (x e z do mundo da mesa, em hit2): 4 cantos do quadrado ou o círculo do disco. */
    private fun physFootPoint(i: Int, k: Int) {
        if (i == 0) {
            val h = phys.size[0]
            val c = cos(phys.ang[0])
            val s = sin(phys.ang[0])
            val lx = if (k == 0 || k == 3) -h else h
            val lz = if (k < 2) -h else h
            hit2[0] = phys.x[0] + lx * c - lz * s
            hit2[1] = phys.z[0] + lx * s + lz * c
        } else {
            val a = k * TWO_PI_F / PHYS_DISC_SEGS
            hit2[0] = phys.x[1] + cos(a) * phys.size[1]
            hit2[1] = phys.z[1] + sin(a) * phys.size[1]
        }
    }

    /** Pinta o contorno do corpo i deitado no tampo (para a sombra), deslocado de (dx, dz). */
    private fun drawPhysFootprint(canvas: Canvas, i: Int, y: Float, dx: Float, dz: Float, color: Int) {
        val n = if (i == 0) 4 else PHYS_DISC_SEGS
        facePath.reset()
        for (k in 0 until n) {
            physFootPoint(i, k)
            if (gameProject(hit2[0] + dx, y, hit2[1] + dz, sp) <= 0f) return
            if (k == 0) facePath.moveTo(sp[0], sp[1]) else facePath.lineTo(sp[0], sp[1])
        }
        facePath.close()
        fillPaint.color = color
        canvas.drawPath(facePath, fillPaint)
    }

    /** Risquinho com uma bolinha no alto do corpo: mostra para onde ele está virado (para ver o giro). */
    private fun drawPhysMark(canvas: Canvas, i: Int, y: Float) {
        val len = phys.size[i] * 0.85f
        val ex = phys.x[i] + cos(phys.ang[i]) * len
        val ez = phys.z[i] + sin(phys.ang[i]) * len
        if (gameProject(phys.x[i], y, phys.z[i], sp) <= 0f) return
        val ax = sp[0]
        val ay = sp[1]
        if (gameProject(ex, y, ez, sp) <= 0f) return
        arrowPaint.strokeWidth = max(panelW * 0.008f, 2f)
        canvas.drawLine(ax, ay, sp[0], sp[1], arrowPaint)
        fillPaint.color = Color.argb(235, 255, 255, 255)
        canvas.drawCircle(sp[0], sp[1], max(panelW * 0.011f, 2f), fillPaint)
    }

    /** O quadrado: um bloco que gira (só as faces que olham para a câmera). */
    private fun drawPhysSquare(canvas: Canvas) {
        val base = gColors[0]
        val y0 = phys.lift[0]
        val y1 = y0 + PHYS_BODY_H
        for (k in 0 until 4) {
            physFootPoint(0, k)
            physCX[k] = hit2[0]
            physCZ[k] = hit2[1]
        }
        for (k in 0 until 4) {
            val k2 = (k + 1) and 3
            val mx = (physCX[k] + physCX[k2]) / 2f
            val mz = (physCZ[k] + physCZ[k2]) / 2f
            var nx = mx - phys.x[0]
            var nz = mz - phys.z[0]
            val nl = hypot(nx, nz)
            if (nl < 1e-6f) continue
            nx /= nl
            nz /= nl
            if (nx * (camE[0] - mx) + nz * (camE[2] - mz) <= 0f) continue        // essa lateral olha para longe
            val f = (0.66f + 0.30f * (nx * 0.4f + nz * 0.7f)).coerceIn(0.42f, 0.95f)
            quad(
                canvas, shade(base, f), true,
                physCX[k], y0, physCZ[k], physCX[k2], y0, physCZ[k2],
                physCX[k2], y1, physCZ[k2], physCX[k], y1, physCZ[k]
            )
        }
        quad(
            canvas, shade(base, 1.0f), true,
            physCX[0], y1, physCZ[0], physCX[1], y1, physCZ[1],
            physCX[2], y1, physCZ[2], physCX[3], y1, physCZ[3]
        )
        drawPhysMark(canvas, 0, y1)
    }

    /** O disco: um cilindro baixo (lateral em fatias, tampa por cima). */
    private fun drawPhysDisc(canvas: Canvas) {
        val base = gColors[2]
        val y0 = phys.lift[1]
        val y1 = y0 + PHYS_BODY_H
        val r = phys.size[1]
        val n = PHYS_DISC_SEGS
        gunPaint.strokeWidth = max(1f, panelW * 0.003f)
        for (k in 0 until n) {
            val a0 = k * TWO_PI_F / n
            val a1 = (k + 1) * TWO_PI_F / n
            val am = (a0 + a1) / 2f
            val nx = cos(am)
            val nz = sin(am)
            if (nx * (camE[0] - (phys.x[1] + nx * r)) + nz * (camE[2] - (phys.z[1] + nz * r)) <= 0f) continue
            val x0 = phys.x[1] + cos(a0) * r
            val z0 = phys.z[1] + sin(a0) * r
            val x1 = phys.x[1] + cos(a1) * r
            val z1 = phys.z[1] + sin(a1) * r
            val p0 = setQuadPoint(0, x0, y0, z0)
            val p1 = setQuadPoint(1, x1, y0, z1)
            val p2 = setQuadPoint(2, x1, y1, z1)
            val p3 = setQuadPoint(3, x0, y1, z0)
            if (!(p0 && p1 && p2 && p3)) continue
            facePath.reset()
            facePath.moveTo(pq[0], pq[1])
            facePath.lineTo(pq[2], pq[3])
            facePath.lineTo(pq[4], pq[5])
            facePath.lineTo(pq[6], pq[7])
            facePath.close()
            val c = shade(base, (0.62f + 0.34f * (nx * 0.4f + nz * 0.7f)).coerceIn(0.42f, 0.95f))
            fillPaint.color = c
            canvas.drawPath(facePath, fillPaint)
            gunPaint.color = c                       // contorno da mesma cor: tapa as frestinhas entre as fatias
            canvas.drawPath(facePath, gunPaint)
        }
        // Tampa.
        facePath.reset()
        var ok = true
        for (k in 0 until n) {
            val a = k * TWO_PI_F / n
            if (gameProject(phys.x[1] + cos(a) * r, y1, phys.z[1] + sin(a) * r, sp) <= 0f) {
                ok = false
                break
            }
            if (k == 0) facePath.moveTo(sp[0], sp[1]) else facePath.lineTo(sp[0], sp[1])
        }
        if (ok) {
            facePath.close()
            fillPaint.color = shade(base, 1.0f)
            canvas.drawPath(facePath, fillPaint)
            canvas.drawPath(facePath, outlinePaint)
        }
        drawPhysMark(canvas, 1, y1)
    }

    /** Anel amarelo no tampo em volta do corpo i (a mão aberta está em cima: é só fechar para segurar). */
    private fun drawPhysRing(canvas: Canvas, i: Int) {
        val steps = 28
        val rw = phys.reach(i) * 1.15f
        var ax = 0f
        var ay = 0f
        var have = false
        for (k in 0..steps) {
            val a = k * TWO_PI_F / steps
            val d = gameProject(phys.x[i] + cos(a) * rw, 0.004f, phys.z[i] + sin(a) * rw, sp)
            if (d > 0f && have) canvas.drawLine(ax, ay, sp[0], sp[1], gunRingPaint)
            ax = sp[0]
            ay = sp[1]
            have = d > 0f
        }
    }

    /** Janela do jogo de física: a mesa 3D com o quadrado e o disco, e uma dica do que fazer. */
    private fun drawPhysPanel(canvas: Canvas) {
        val bw = hudW()
        rect.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        canvas.save()
        canvas.clipRect(rect)
        drawGameTable(canvas)
        for (i in 0..1) {
            val o = phys.lift[i] * 0.3f
            drawPhysFootprint(canvas, i, 0.002f, o, o, Color.argb(85, 0, 0, 0))
        }
        // Do mais longe para o mais perto da câmera.
        val d0 = gameProject(phys.x[0], PHYS_BODY_H / 2f, phys.z[0], sp)
        val d1 = gameProject(phys.x[1], PHYS_BODY_H / 2f, phys.z[1], sp)
        if (d0 >= d1) {
            drawPhysSquare(canvas)
            drawPhysDisc(canvas)
        } else {
            drawPhysDisc(canvas)
            drawPhysSquare(canvas)
        }
        for (i in 0..1) if (physHover[i]) drawPhysRing(canvas, i)
        canvas.restore()

        var holding = false
        for (h in 0 until MAX_HANDS) if (physHeld[h] >= 0) holding = true
        var hover = false
        if (physHover[0] || physHover[1]) hover = true
        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.color = Color.WHITE
        thinPaint.textSize = bw * 0.055f
        canvas.drawText("Física (teste)", hudX(), hudY1(), thinPaint)
        thinPaint.textSize = bw * 0.034f
        val tip: String
        if (holding) {
            thinPaint.color = Color.rgb(160, 235, 150)
            tip = "Segurando. Abra a mão para soltar (ou arremessar)."
        } else if (hover) {
            thinPaint.color = Color.rgb(255, 235, 120)
            tip = "Feche a mão para segurar."
        } else {
            thinPaint.color = Color.argb(200, 255, 255, 255)
            tip = "Empurre com a mão. Feche em cima para segurar."
        }
        canvas.drawText(tip, hudX(), hudY2(), thinPaint)
        thinPaint.color = Color.WHITE
    }

    // ---------- jogo do robô (teste) ----------

    /** Engrenagem de raio 1 (9 dentes), desenhada de frente; é escalada e girada na hora de desenhar. */
    private fun buildRobotGear() {
        robGearPath.reset()
        val teeth = 9
        val step = TWO_PI_F / teeth
        val da = floatArrayOf(-0.30f, -0.18f, 0.18f, 0.30f)
        val dr = floatArrayOf(0.76f, 1f, 1f, 0.76f)
        var first = true
        for (k in 0 until teeth) {
            for (j in 0 until 4) {
                val a = k * step + da[j] * step
                val px = cos(a) * dr[j]
                val py = sin(a) * dr[j]
                if (first) {
                    robGearPath.moveTo(px, py)
                    first = false
                } else {
                    robGearPath.lineTo(px, py)
                }
            }
        }
        robGearPath.close()
    }

    /** Volta o robô para montado, no lugar, e prepara onde cada peça fica quando desmontada. */
    private fun resetRobot() {
        robotInit = true
        robotLastMs = 0L
        robState = 0
        robExp = 0f
        robActive = false
        robBothSince = 0L
        robLostSince = 0L
        robRatio = 0f
        robStartRatio = 0f
        robCloseRatio = 2f
        robChangeAt = 0L
        robHeld = -1
        robDepthK = 1f
        for (h in 0 until MAX_HANDS) robPeace[h] = false
        for (i in 0 until ROB_PARTS) {
            robDX[i] = robAX[i] * ROB_SCALE
            robDY[i] = robAY[i] * ROB_SCALE
            robDZ[i] = robAZ[i] * ROB_SCALE + ROB_Z
            robSD[i] = -1f
        }
        robDefaultFree()
    }

    /** Cada peça vai para o seu lugar de "desmontado" (o robô se abre sempre do mesmo jeito). */
    private fun robDefaultFree() {
        for (i in 0 until ROB_PARTS) {
            robFX[i] = robEX[i] * ROB_SCALE
            robFY[i] = robEY[i] * ROB_SCALE
            robFZ[i] = robEZ[i] * ROB_SCALE + ROB_Z
        }
    }

    /** Distância do ponto k da mão (que começa em b) até o pulso, em pixels da imagem. */
    private fun robDist(b: Int, k: Int): Float = hypot(robLmX[b + k] - robLmX[b], robLmY[b + k] - robLmY[b])

    /**
     * A mão h faz o sinal de paz (✌)? Indicador e médio esticados (a ponta bem mais longe do pulso que a junta do meio)
     * e anelar e mindinho dobrados. O polegar não importa. Só usa distâncias na imagem, então não depende de z.
     */
    private fun robIsPeace(h: Int): Boolean {
        val b = h * 21
        val hs = robDist(b, MIDDLE_MCP)
        if (hs < 8f) return false
        val indexUp = robDist(b, 8) > robDist(b, 6) * 1.12f && robDist(b, 8) > hs * 1.5f
        val middleUp = robDist(b, 12) > robDist(b, 10) * 1.12f && robDist(b, 12) > hs * 1.6f
        val ringDown = robDist(b, 16) < robDist(b, 14) * 1.06f
        val pinkyDown = robDist(b, 20) < robDist(b, 18) * 1.06f
        return indexUp && middleUp && ringDown && pinkyDown
    }

    /**
     * Um passo do jogo do robô: câmera, sinal de paz nas duas mãos, montar/desmontar e posição de cada peça.
     * Desmontar: ✌ nas duas mãos e afastar uma da outra (ROB_SPREAD tamanhos de mão); as peças acompanham o afastar
     * um pouco e, passando do ponto, voam para o lugar de desmontado. Montar: ✌ nas duas mãos e juntar de volta
     * (até ROB_NEAR tamanhos de mão de onde as mãos estavam ao desmontar).
     */
    private fun stepRobot(iw: Float, ih: Float, seenHands: Int) {
        val now = SystemClock.uptimeMillis()
        if (!robotInit) resetRobot()
        val dt = if (robotLastMs == 0L) 0.016f else ((now - robotLastMs) / 1000f).coerceIn(0.001f, 0.05f)
        robotLastMs = now
        updateGameCamera(dt, iw, ih)

        // Quem faz o sinal de paz?
        var cnt = 0
        var ha = -1
        var hb = -1
        for (h in 0 until MAX_HANDS) {
            val ok = h < seenHands && robHandOk[h]
            robPeace[h] = ok && robIsPeace(h)
            if (ok) {
                val b = h * 21
                robHandS[h] = robDist(b, MIDDLE_MCP)
                robPalmX[h] = (robLmX[b] + robLmX[b + 5] + robLmX[b + 9] + robLmX[b + 13] + robLmX[b + 17]) / 5f
                robPalmY[h] = (robLmY[b] + robLmY[b + 5] + robLmY[b + 9] + robLmY[b + 13] + robLmY[b + 17]) / 5f
            }
            if (robPeace[h]) {
                cnt++
                if (ha < 0) ha = h else if (hb < 0) hb = h
            }
        }
        if (cnt >= 2 && ha >= 0 && hb >= 0) {
            val sz = max(1f, (robHandS[ha] + robHandS[hb]) / 2f)
            val sep = hypot(robPalmX[ha] - robPalmX[hb], robPalmY[ha] - robPalmY[hb]) / sz
            if (robBothSince == 0L) {
                robBothSince = now
                robRatio = sep
            } else {
                robRatio += (sep - robRatio) * 0.5f
            }
            robLostSince = 0L
        } else if (robBothSince != 0L) {
            // A detecção falha de vez em quando: o ✌ pode sumir por um instante sem cancelar.
            if (robLostSince == 0L) robLostSince = now
            if (now - robLostSince > ROB_LOST_MS) {
                robBothSince = 0L
                robLostSince = 0L
            }
        }
        val wasActive = robActive
        robActive = robBothSince != 0L && now - robBothSince >= ROB_HOLD_MS
        if (robActive && !wasActive) robStartRatio = robRatio

        var previewTarget = 0f
        if (robActive) {
            if (robState == 0) {
                val rel = robRatio - robStartRatio
                previewTarget = (rel / ROB_SPREAD).coerceIn(0f, 1f) * 0.5f      // as peças já começam a se soltar
                if (rel >= ROB_SPREAD && now - robChangeAt > 700L) {
                    robState = 1
                    robChangeAt = now
                    robCloseRatio = robStartRatio
                    robDepthK = 1f
                    robDefaultFree()
                }
            } else if (robHeld < 0 && robRatio <= robCloseRatio + ROB_NEAR && now - robChangeAt > 900L) {
                robState = 0
                robChangeAt = now
                robStartRatio = robRatio       // para afastar de novo é preciso afastar mais um pouco a partir daqui
            }
        }
        val target = if (robState == 1) 1f else previewTarget
        robExp += (target - robExp) * min(1f, dt * ROB_EASE)
        if (abs(target - robExp) < 0.002f) robExp = target

        // Onde cada peça está agora (entre o lugar de montado e o de desmontado) e onde aparece na tela.
        val e = robExp
        val tsec = now / 1000f
        for (i in 0 until ROB_PARTS) {
            val ax = robAX[i] * ROB_SCALE
            val ay = robAY[i] * ROB_SCALE
            val az = robAZ[i] * ROB_SCALE + ROB_Z
            robDX[i] = ax + (robFX[i] - ax) * e
            robDY[i] = ay + (robFY[i] - ay) * e
            robDZ[i] = az + (robFZ[i] - az) * e
            if (i != robHeld) robDY[i] += sin(tsec * 1.7f + i * 0.9f) * ROB_BOB * e      // as peças balançam no ar
            robSD[i] = gameProject(robDX[i], robDY[i], robDZ[i], sp)
            robSX[i] = sp[0]
            robSY[i] = sp[1]
        }
    }

    /** Raio (na cena) da área de pegar da peça i. */
    private fun robPartRadius(i: Int): Float {
        val m = if (robShape[i] == 0) max(robW[i], max(robH[i], robD[i])) / 2f else max(robW[i], robH[i]) / 2f
        return m * ROB_SCALE
    }

    /** Qual peça está debaixo da pinça (px, py)? Só dá para pegar com o robô desmontado. -1 = nenhuma. */
    private fun pickRobotPart(px: Float, py: Float): Int {
        if (robState != 1 || robExp < 0.85f) return -1
        var best = -1
        var bestScore = Float.MAX_VALUE
        val minR = max(panelW, panelH) * ROB_PICK_R
        for (i in 0 until ROB_PARTS) {
            val zc = robSD[i]
            if (zc <= 0f) continue
            val hitR = max(vpF * robPartRadius(i) / zc * 1.15f, minR)
            val d = hypot(px - robSX[i], py - robSY[i])
            if (d <= hitR) {
                val score = d / hitR + zc * 0.02f
                if (score < bestScore) {
                    best = i
                    bestScore = score
                }
            }
        }
        return best
    }

    /** Começou a segurar a peça robHeld com a pinça em (px, py): guarda a que distância ela está e a diferença até a pinça. */
    private fun startRobotDrag(px: Float, py: Float, handSize: Float) {
        val p = robHeld
        if (p < 0) return
        robGrabZc = max(0.3f, robSD[p])
        robGrabSize = max(1f, handSize)
        robDepthK = 1f
        val a = (px - vpCX) / vpF
        val b = -(py - vpCY) / vpF
        robOffX = robDX[p] - (camE[0] + robGrabZc * (camF[0] + a * camR[0] + b * camU[0]))
        robOffY = robDY[p] - (camE[1] + robGrabZc * (camF[1] + a * camR[1] + b * camU[1]))
        robOffZ = robDZ[p] - (camE[2] + robGrabZc * (camF[2] + a * camR[2] + b * camU[2]))
    }

    /**
     * Leva a peça segurada até a pinça (px, py), na mesma distância da câmera de quando você pegou. Chegar a mão perto
     * da câmera (a mão fica maior) traz a peça para perto; afastar a mão (a mão fica menor) manda a peça para longe.
     */
    private fun dragRobot(px: Float, py: Float, handSize: Float) {
        val p = robHeld
        if (p < 0 || robState != 1) return
        val k = (robGrabSize / max(1f, handSize)).coerceIn(0.5f, 1.8f)
        robDepthK += (k - robDepthK) * 0.2f
        val zc = (robGrabZc * robDepthK).coerceIn(0.35f, 2.4f)
        val a = (px - vpCX) / vpF
        val b = -(py - vpCY) / vpF
        robFX[p] = (camE[0] + zc * (camF[0] + a * camR[0] + b * camU[0]) + robOffX).coerceIn(-0.9f, 0.9f)
        robFY[p] = (camE[1] + zc * (camF[1] + a * camR[1] + b * camU[1]) + robOffY).coerceIn(0.04f, 1.2f)
        robFZ[p] = (camE[2] + zc * (camF[2] + a * camR[2] + b * camU[2]) + robOffZ).coerceIn(-0.8f, 0.9f)
    }

    // ---------- desenho do robô ----------

    /** Cor da peça com o brilho f e a transparência alpha (0 a 255). */
    private fun robRgb(c: Int, f: Float, alpha: Int): Int = Color.argb(
        alpha.coerceIn(0, 255),
        min(255, (Color.red(c) * f).toInt()),
        min(255, (Color.green(c) * f).toInt()),
        min(255, (Color.blue(c) * f).toInt())
    )

    /** Brilho de uma face com a normal (nx, ny, nz): a luz vem de cima, da frente e da direita. */
    private fun robLight(nx: Float, ny: Float, nz: Float): Float =
        0.70f + 0.45f * max(0f, nx * 0.35f + ny * 0.80f + nz * 0.50f)

    private fun robSmooth(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Transparência da peça i: as de dentro aparecem aos poucos e o tronco fica quase de vidro quando aberto. */
    private fun robAlpha(i: Int): Int = when (i) {
        5, 6 -> (255f - 125f * robSmooth(0.2f, 0.9f, robExp)).toInt()
        7, 8, 9, 10 -> (255f * robSmooth(0.12f, 0.55f, robExp)).toInt()
        else -> 255
    }

    /** Um quadrilátero da cena com cor, transparência e brilho; contorno fino escuro. */
    private fun robQuad(
        canvas: Canvas, color: Int, alpha: Int, f: Float,
        x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float
    ) {
        val a = setQuadPoint(0, x0, y0, z0)
        val b = setQuadPoint(1, x1, y1, z1)
        val c = setQuadPoint(2, x2, y2, z2)
        val d = setQuadPoint(3, x3, y3, z3)
        if (!(a && b && c && d)) return
        facePath.reset()
        facePath.moveTo(pq[0], pq[1])
        facePath.lineTo(pq[2], pq[3])
        facePath.lineTo(pq[4], pq[5])
        facePath.lineTo(pq[6], pq[7])
        facePath.close()
        fillPaint.color = robRgb(color, f, alpha)
        canvas.drawPath(facePath, fillPaint)
        robLinePaint.color = Color.argb(alpha * 150 / 255, 8, 12, 28)
        canvas.drawPath(facePath, robLinePaint)
    }

    /** O polígono de n pontos em robPX/robPY, preenchido. */
    private fun robPoly(canvas: Canvas, color: Int, alpha: Int, f: Float, n: Int) {
        facePath.reset()
        facePath.moveTo(robPX[0], robPY[0])
        for (k in 1 until n) facePath.lineTo(robPX[k], robPY[k])
        facePath.close()
        fillPaint.color = robRgb(color, f, alpha)
        canvas.drawPath(facePath, fillPaint)
        robLinePaint.color = Color.argb(alpha * 150 / 255, 8, 12, 28)
        canvas.drawPath(facePath, robLinePaint)
    }

    /** Círculo horizontal (y fixo) de n pontos, na tela, em robPX/robPY. false se algum ponto fica atrás da câmera. */
    private fun robRing(x: Float, y: Float, z: Float, r: Float, n: Int): Boolean {
        for (k in 0 until n) {
            val a = k * TWO_PI_F / n
            if (gameProject(x + r * cos(a), y, z + r * sin(a), sp) <= 0f) return false
            robPX[k] = sp[0]
            robPY[k] = sp[1]
        }
        return true
    }

    /** Caixa reta: só as faces que olham para a câmera (nenhuma esconde a outra, então a ordem não importa). */
    private fun robBox(canvas: Canvas, x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, color: Int, alpha: Int) {
        val hx = w / 2f
        val hy = h / 2f
        val hz = d / 2f
        if (camE[0] > x + hx) robQuad(canvas, color, alpha, robLight(1f, 0f, 0f),
            x + hx, y - hy, z + hz, x + hx, y - hy, z - hz, x + hx, y + hy, z - hz, x + hx, y + hy, z + hz)
        if (camE[0] < x - hx) robQuad(canvas, color, alpha, robLight(-1f, 0f, 0f),
            x - hx, y - hy, z - hz, x - hx, y - hy, z + hz, x - hx, y + hy, z + hz, x - hx, y + hy, z - hz)
        if (camE[1] > y + hy) robQuad(canvas, color, alpha, robLight(0f, 1f, 0f),
            x - hx, y + hy, z + hz, x + hx, y + hy, z + hz, x + hx, y + hy, z - hz, x - hx, y + hy, z - hz)
        if (camE[1] < y - hy) robQuad(canvas, color, alpha, robLight(0f, -1f, 0f),
            x - hx, y - hy, z - hz, x + hx, y - hy, z - hz, x + hx, y - hy, z + hz, x - hx, y - hy, z + hz)
        if (camE[2] > z + hz) robQuad(canvas, color, alpha, robLight(0f, 0f, 1f),
            x - hx, y - hy, z + hz, x + hx, y - hy, z + hz, x + hx, y + hy, z + hz, x - hx, y + hy, z + hz)
        if (camE[2] < z - hz) robQuad(canvas, color, alpha, robLight(0f, 0f, -1f),
            x + hx, y - hy, z - hz, x - hx, y - hy, z - hz, x - hx, y + hy, z - hz, x + hx, y + hy, z - hz)
    }

    /** Cilindro em pé (um prisma de 14 lados): só os lados que olham para a câmera, mais a tampa de cima. */
    private fun robCyl(canvas: Canvas, x: Float, y: Float, z: Float, r: Float, h: Float, color: Int, alpha: Int) {
        val n = 14
        val y0 = y - h / 2f
        val y1 = y + h / 2f
        for (k in 0 until n) {
            val a0 = k * TWO_PI_F / n
            val a1 = (k + 1) * TWO_PI_F / n
            val nx = cos((a0 + a1) / 2f)
            val nz = sin((a0 + a1) / 2f)
            if ((camE[0] - x) * nx + (camE[2] - z) * nz <= r * 0.975f) continue
            robQuad(canvas, color, alpha, robLight(nx, 0f, nz),
                x + r * cos(a0), y0, z + r * sin(a0), x + r * cos(a1), y0, z + r * sin(a1),
                x + r * cos(a1), y1, z + r * sin(a1), x + r * cos(a0), y1, z + r * sin(a0))
        }
        if (camE[1] > y1 && robRing(x, y1, z, r, n)) robPoly(canvas, color, alpha, robLight(0f, 1f, 0f), n)
        if (camE[1] < y0 && robRing(x, y0, z, r, n)) robPoly(canvas, color, alpha, robLight(0f, -1f, 0f), n)
    }

    /** Esfera: um círculo com três tons (sombra, cor e brilho) para parecer redondo. */
    private fun robSphere(canvas: Canvas, x: Float, y: Float, z: Float, r: Float, color: Int, alpha: Int) {
        val zc = gameProject(x, y, z, sp)
        if (zc <= 0f) return
        val sx = sp[0]
        val sy = sp[1]
        val rr = vpF * r / zc
        if (rr < 1f) return
        fillPaint.color = robRgb(color, 0.72f, alpha)
        canvas.drawCircle(sx, sy, rr, fillPaint)
        fillPaint.color = robRgb(color, 1f, alpha)
        canvas.drawCircle(sx + rr * 0.12f, sy - rr * 0.14f, rr * 0.82f, fillPaint)
        fillPaint.color = robRgb(color, 1.18f, alpha)
        canvas.drawCircle(sx + rr * 0.20f, sy - rr * 0.26f, rr * 0.52f, fillPaint)
        fillPaint.color = Color.argb(alpha * 130 / 255, 255, 255, 255)
        canvas.drawCircle(sx + rr * 0.30f, sy - rr * 0.38f, rr * 0.20f, fillPaint)
        robLinePaint.color = Color.argb(alpha * 120 / 255, 8, 12, 28)
        canvas.drawCircle(sx, sy, rr, robLinePaint)
    }

    /** Engrenagem: sempre de frente para você, girando devagar. */
    private fun robGear(canvas: Canvas, x: Float, y: Float, z: Float, r: Float, color: Int, alpha: Int, spin: Float) {
        val zc = gameProject(x, y, z, sp)
        if (zc <= 0f) return
        val sx = sp[0]
        val sy = sp[1]
        val rr = vpF * r / zc
        if (rr < 1f) return
        canvas.save()
        canvas.translate(sx, sy)
        canvas.rotate(spin)
        canvas.scale(rr, rr)
        fillPaint.color = robRgb(color, 0.85f, alpha)
        canvas.drawPath(robGearPath, fillPaint)
        canvas.restore()
        fillPaint.color = robRgb(color, 1.15f, alpha)
        canvas.drawCircle(sx, sy, rr * 0.62f, fillPaint)
        fillPaint.color = Color.argb(alpha * 200 / 255, 30, 34, 46)
        canvas.drawCircle(sx, sy, rr * 0.22f, fillPaint)
    }

    /** Círculo colado na face da frente (z = fz) de uma peça; só aparece se a câmera está na frente dela. */
    private fun robFrontDot(canvas: Canvas, cx: Float, cy: Float, fz: Float, r: Float, color: Int, alpha: Int) {
        if (camE[2] <= fz) return
        val n = 16
        for (k in 0 until n) {
            val a = k * TWO_PI_F / n
            if (gameProject(cx + r * cos(a), cy + r * sin(a), fz + 0.0015f, sp) <= 0f) return
            robPX[k] = sp[0]
            robPY[k] = sp[1]
        }
        facePath.reset()
        facePath.moveTo(robPX[0], robPY[0])
        for (k in 1 until n) facePath.lineTo(robPX[k], robPY[k])
        facePath.close()
        fillPaint.color = Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawPath(facePath, fillPaint)
    }

    /** Sombra suave no chão (uma elipse escura) embaixo de uma peça. */
    private fun robShadow(canvas: Canvas, x: Float, y: Float, z: Float, r: Float, alpha: Int) {
        if (alpha <= 0) return
        if (!robRing(x, 0.0015f, z, r, 12)) return
        facePath.reset()
        facePath.moveTo(robPX[0], robPY[0])
        for (k in 1 until 12) facePath.lineTo(robPX[k], robPY[k])
        facePath.close()
        fillPaint.color = Color.argb(alpha, 0, 0, 0)
        canvas.drawPath(facePath, fillPaint)
    }

    /** Desenha a peça i (já com a sua transparência). */
    private fun drawRobotPart(canvas: Canvas, i: Int, alpha: Int, tsec: Float) {
        val x = robDX[i]
        val y = robDY[i]
        val z = robDZ[i]
        val s = ROB_SCALE
        val w = robW[i] * s
        val h = robH[i] * s
        val d = robD[i] * s
        val color = robColor[i]
        when (robShape[i]) {
            0 -> {
                robBox(canvas, x, y, z, w, h, d, color, alpha)
                if (i == 6) {
                    // Peito: um botão redondo azul-claro.
                    robFrontDot(canvas, x, y + 0.012f * s, z + d / 2f, 0.062f * s, Color.rgb(20, 100, 190), alpha)
                    robFrontDot(canvas, x, y + 0.012f * s, z + d / 2f, 0.046f * s, Color.rgb(64, 224, 240), alpha)
                    robFrontDot(canvas, x - 0.014f * s, y + 0.026f * s, z + d / 2f, 0.014f * s, Color.WHITE, alpha * 150 / 255)
                } else if (i == 12) {
                    // Olhos.
                    for (k in 0..1) {
                        val ex = x + (if (k == 0) -0.042f else 0.042f) * s
                        robFrontDot(canvas, ex, y + 0.006f * s, z + d / 2f, 0.026f * s, Color.rgb(64, 224, 240), alpha)
                        robFrontDot(canvas, ex - 0.007f * s, y + 0.014f * s, z + d / 2f, 0.009f * s, Color.WHITE, alpha * 190 / 255)
                    }
                } else if (i == 8) {
                    // Bateria: o pino de cima.
                    robBox(canvas, x, y + h / 2f + 0.009f * s, z, 0.024f * s, 0.018f * s, 0.016f * s, Color.rgb(176, 182, 196), alpha)
                } else if (i == 9) {
                    // Placa: três chips em cima.
                    val cz = z + d / 2f + 0.004f * s
                    robBox(canvas, x - 0.020f * s, y + 0.016f * s, cz, 0.024f * s, 0.018f * s, 0.008f * s, Color.rgb(40, 44, 56), alpha)
                    robBox(canvas, x + 0.016f * s, y + 0.010f * s, cz, 0.030f * s, 0.024f * s, 0.008f * s, Color.rgb(40, 44, 56), alpha)
                    robBox(canvas, x - 0.010f * s, y - 0.020f * s, cz, 0.036f * s, 0.014f * s, 0.008f * s, Color.rgb(255, 202, 40), alpha)
                }
            }
            1 -> robCyl(canvas, x, y, z, w / 2f, h, color, alpha)
            2 -> {
                if (i == 7) {
                    // Núcleo: brilha, pulsando.
                    val zc = gameProject(x, y, z, sp)
                    if (zc > 0f) {
                        val rr = vpF * (w / 2f) / zc
                        val pulse = 0.65f + 0.35f * sin(tsec * 3f)
                        fillPaint.color = Color.argb((alpha * 0.22f * pulse).toInt(), 64, 224, 240)
                        canvas.drawCircle(sp[0], sp[1], rr * 2.2f, fillPaint)
                        fillPaint.color = Color.argb((alpha * 0.32f * pulse).toInt(), 64, 224, 240)
                        canvas.drawCircle(sp[0], sp[1], rr * 1.5f, fillPaint)
                    }
                }
                robSphere(canvas, x, y, z, w / 2f, color, alpha)
            }
            else -> robGear(canvas, x, y, z, w / 2f, color, alpha, tsec * 45f)
        }
    }

    /** O robô inteiro: sombras no chão, depois as peças da mais longe para a mais perto da câmera. */
    private fun drawRobotScene(canvas: Canvas) {
        val e = robExp
        val tsec = SystemClock.uptimeMillis() / 1000f
        // Sombras (as peças de dentro não fazem sombra).
        for (i in 0 until ROB_PARTS) {
            if (i in 7..10 || robSD[i] <= 0f) continue
            val r = (if (robShape[i] == 0) max(robW[i], robD[i]) else robW[i]) * 0.5f * ROB_SCALE * 1.1f
            val high = (1f - robDY[i] / 1.0f * 0.6f).coerceIn(0.3f, 1f)
            robShadow(canvas, robDX[i], robDY[i], robDZ[i], r, ((9f + 12f * e) * high).toInt())
        }
        var n = 0
        for (i in 0 until ROB_PARTS) {
            if (robSD[i] <= 0f || robAlpha(i) < 6) continue
            robOrder[n++] = i
        }
        for (a in 1 until n) {                           // do mais longe para o mais perto
            val v = robOrder[a]
            var b = a - 1
            while (b >= 0 && robSD[robOrder[b]] < robSD[v]) {
                robOrder[b + 1] = robOrder[b]
                b--
            }
            robOrder[b + 1] = v
        }
        for (k in 0 until n) drawRobotPart(canvas, robOrder[k], robAlpha(robOrder[k]), tsec)
        // Anel amarelo na peça que a pinça segura.
        val hp = robHeld
        if (hp >= 0 && robSD[hp] > 0f) {
            val hitR = max(vpF * robPartRadius(hp) / robSD[hp] * 1.15f, max(panelW, panelH) * ROB_PICK_R)
            canvas.drawCircle(robSX[hp], robSY[hp], hitR, gunRingPaint)
        }
    }

    /** Legenda no pé da tela (como no vídeo), encolhendo o texto se não couber. */
    // ---- Jogo "Humano": boneco voxel com física (só no mundo virtual) ----
    // Pontos: 0 cabeça, 1 peito, 2 quadril, 3/4 ombros, 5/6 cotovelos, 7/8 mãos, 9/10 coxas, 11/12 joelhos, 13/14 pés.
    // Cada ponto: x = direita na tela, y = para a frente do boneco, z = altura (metros).
    private val duRest0 = floatArrayOf(
        0f,0f,1.60f, 0f,0f,1.40f, 0f,0f,0.94f, -.25f,0f,1.38f, .25f,0f,1.38f, -.31f,0f,1.11f, .31f,0f,1.11f,
        -.33f,0f,.85f, .33f,0f,.85f, -.11f,0f,.91f, .11f,0f,.91f, -.12f,0f,.50f, .12f,0f,.50f, -.12f,0f,.09f, .12f,0f,.09f)
    private val duLinks0 = intArrayOf(0,1, 1,2, 1,3, 1,4, 3,4, 2,9, 2,10, 9,10, 2,3, 2,4, 3,9, 4,10, 3,10, 4,9, 0,3, 0,4,
        3,5, 5,7, 4,6, 6,8, 9,11, 11,13, 10,12, 12,14)
    private val duRest = duRest0.copyOf(75)  // até 9 pontos extras, um por parte cortada
    private val duLinks = duLinks0.copyOf()
    private val duLoose = BooleanArray(25)    // ponto de um pedaço solto
    private var duN = 15
    private val duCutJ = BooleanArray(10)     // cabeça, ombros, cotovelos, quadris, joelhos
    private val duHits = IntArray(10)
    private val duCutTime = LongArray(10)
    private var duHeadGone = false
    private var duHeadHits = 0
    private var duShakeUntil = 0L
    private var duParts0: List<FloatArray>? = null
    private val duP = FloatArray(75)
    private val duQ = FloatArray(75)          // posição do quadro anterior (Verlet)
    private var duInit = false
    private var duLast = 0L
    private var duMuscle = 1f                 // 1 = firme em pé, 0 = mole (caído)
    private var duDownUntil = 0L
    private var duBX = 0f                     // onde ele fica em pé
    private var duBY = 2.2f
    private var duSX = 1f                     // direção "direita" dele
    private var duSY = 0f
    private val duHX = FloatArray(MAX_HANDS)
    private val duHY = FloatArray(MAX_HANDS)
    private val duVX = FloatArray(MAX_HANDS)
    private val duVY = FloatArray(MAX_HANDS)
    private val duSeen = LongArray(MAX_HANDS)
    private val duHitAt = LongArray(MAX_HANDS)
    private val duOpenAt = LongArray(MAX_HANDS)
    private val duFist = BooleanArray(MAX_HANDS)
    private val duHeld = IntArray(MAX_HANDS) { -1 }
    private val duHeldD = FloatArray(MAX_HANDS)
    private val duHeldS = FloatArray(MAX_HANDS)
    private val duDeb = FloatArray(160 * 7)    // cubinhos soltos: posição, velocidade, vida
    private val duDebC = IntArray(160)
    private var duDebNext = 0
    private val duQuad = FloatArray(3000 * 8)
    private val duQuadC = IntArray(3000)
    private var duQuadN = 0
    private val duPath = Path()
    private val duPaint = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }

    // ---- Armas e ferimentos ----
    private var duArmed = false               // faca na mão
    private var duKX = 0f
    private var duKY = 0f
    private var duKAX = 0f                    // direção da lâmina na tela
    private var duKAY = -1f
    private var duKC = 10f                    // tamanho de um cubinho da faca
    private var duTipX = 0f
    private var duTipY = 0f
    private var duKnifeSeen = 0L
    private var duBloody = false
    private val duPinch = BooleanArray(MAX_HANDS)
    private val duDist = FloatArray(MAX_HANDS)    // distância da mão até a câmera (metros, estimada)
    private val duReach = BooleanArray(MAX_HANDS) // braço esticado: pode tocar no boneco
    private var duRange = prefs.getInt("du_alcance", 1).coerceIn(0, 2)
    private val duRangeM = floatArrayOf(0.36f, 0.44f, 0.52f)
    private val duRangeName = arrayOf("Curto", "Médio", "Longo")
    private val duDmg = IntArray(9000)        // por cubinho: 0 inteiro, 1 rasgado, 2 corte fundo
    private val duCutAt = LongArray(9000)
    private val duQuadId = IntArray(3000)
    private var duCurId = -1
    private val duStain = FloatArray(150 * 3)  // manchas no chão: x, y, tamanho
    private var duStainN = 0
    private val duBlood = Color.rgb(150, 8, 14)

    private fun duHeal() {
        duDmg.fill(0); duCutAt.fill(0L); duDeb.fill(0f); duStainN = 0; duBloody = false
        // Cola o boneco de volta.
        val orig = duParts0 ?: duParts.map { it.copyOf() }.also { duParts0 = it }
        for (n in duParts.indices) orig[n].copyInto(duParts[n])
        duLinks0.copyInto(duLinks)
        duN = 15
        duLoose.fill(false); duCutJ.fill(false); duHits.fill(0); duHeadGone = false; duHeadHits = 0; duOrgN = 0; duRope = false; duSpilled = false; duShakeUntil = 0L; duHeld.fill(-1)
        for (i in 0 until 15) for (k in 0..2) { duP[i * 3 + k] = duTarget(i, k); duQ[i * 3 + k] = duP[i * 3 + k] }
        duMuscle = 1f
        duDownUntil = 0L
    }

    /** Botões do menu de armas (x0, y0, x1, y1 em fração da tela). */
    private fun duBtn(n: Int): FloatArray {
        val top = floatArrayOf(0.22f, 0.48f, 0.64f)[n]
        val bottom = floatArrayOf(0.45f, 0.61f, 0.77f)[n]
        return floatArrayOf(panelLeft + panelW * 0.83f, panelTop + panelH * top,
            panelLeft + panelW * 0.98f, panelTop + panelH * bottom)
    }

    private fun duMenuTap(mx: Float, my: Float, px: Float, py: Float): Boolean {
        for (n in 0..2) {
            val b = duBtn(n)
            if (mx < b[0] || mx > b[2] || my < b[1] || my > b[3]) continue
            when (n) {
                0 -> { duArmed = !duArmed; duKX = px; duKY = py; duKnifeSeen = 0L }
                1 -> duHeal()
                else -> { duRange = (duRange + 1) % 3; prefs.edit().putInt("du_alcance", duRange).apply() }
            }
            return true
        }
        return false
    }

    /** Cubinho do corpo que está por cima no ponto (x, y) da tela. -1 = nenhum. */
    private fun duCellAt(x: Float, y: Float): Int {
        for (q in duQuadN - 1 downTo 0) {
            if (duQuadId[q] < 0) continue
            var pos = 0
            var neg = 0
            for (n in 0 until 4) {
                val a = q * 8 + n * 2
                val b = q * 8 + ((n + 1) % 4) * 2
                val cr = (duQuad[b] - duQuad[a]) * (y - duQuad[a + 1]) - (duQuad[b + 1] - duQuad[a + 1]) * (x - duQuad[a])
                if (cr > 0f) pos++ else if (cr < 0f) neg++
            }
            if (pos == 0 || neg == 0) return duQuadId[q]
        }
        return -1
    }

    /** A faca segue a mão; a ponta em movimento corta onde passa. */
    private fun duKnife(dx: Float, dy: Float, px: Float, py: Float, size: Float, now: Long, dt: Float, reach: Boolean) {
        val l = hypot(dx, dy).coerceAtLeast(1f)
        val fresh = now - duKnifeSeen > 200
        var ax = if (fresh) dx / l else duKAX * 0.5f + dx / l * 0.5f
        var ay = if (fresh) dy / l else duKAY * 0.5f + dy / l * 0.5f
        val al = hypot(ax, ay).coerceAtLeast(0.01f)
        ax /= al; ay /= al
        val c = size * 0.17f
        val tx = px + duA3[0] * c * 11f
        val ty = py + duA3[1] * c * 11f
        val speed = if (fresh) 0f else hypot(tx - duTipX, ty - duTipY) / dt / size
        val ox = duTipX
        val oy = duTipY
        duKX = px; duKY = py; duKAX = ax; duKAY = ay; duKC = c; duTipX = tx; duTipY = ty; duKnifeSeen = now
        if (speed < 1.2f || !reach) return      // braço recolhido não corta
        for (n in 0..11) {
            val t = n / 11f
            // caminho da ponta (o risco do corte) e um pedaço da lâmina (estocada)
            val id = if (n % 3 == 0) duCellAt(px + duA3[0] * c * (8 + n / 3), py + duA3[1] * c * (8 + n / 3))
                     else duCellAt(ox + (tx - ox) * t, oy + (ty - oy) * t)
            if (id < 0 || now - duCutAt[id] < 500) continue
            duCutAt[id] = now
            duDmg[id] = min(2, duDmg[id] + 1)
            duMuscle = min(duMuscle, 0.8f)
            val joint = intArrayOf(0, 9, 9, 1, 2, 3, 4, 3, 4, 5, 6, 7, 8, 7, 8)[id / 600]
            // Cortes suficientes na mesma parte: ela se solta.
            if (joint >= 0 && !duCutJ[joint] && ++duHits[joint] >= intArrayOf(10, 5, 5, 4, 4, 7, 7, 6, 6, 20)[joint]) duSever(joint, now)
            if (joint == 9 && duHits[9] >= 9) duGuts(false)
        }
    }

    /** Morto ou sem perna: não levanta mais (até Curar). */
    private fun duDown() = duCutJ[0] || duCutJ[5] || duCutJ[6] || duCutJ[7] || duCutJ[8] || duCutJ[9]

    private fun duLink(a: Int, b: Int, na: Int, nb: Int) {
        var j = 0
        while (j < duLinks.size) {
            if (duLinks[j] == a && duLinks[j + 1] == b) { duLinks[j] = na; duLinks[j + 1] = nb }
            j += 2
        }
    }

    /** Solta a parte: cria um ponto novo na junta e passa o pedaço para ele. */
    private fun duSever(j: Int, now: Long) {
        val from = intArrayOf(1, 3, 4, 5, 6, 9, 10, 11, 12, 2)[j]
        val n = duN++
        for (k in 0..2) { duRest[n * 3 + k] = duRest[from * 3 + k]; duP[n * 3 + k] = duP[from * 3 + k]; duQ[n * 3 + k] = duQ[from * 3 + k] }
        val pts: IntArray
        when (j) {
            0 -> { duParts[0][1] = n.toFloat(); duLink(0, 1, n, 0); duLink(0, 3, 0, 0); duLink(0, 4, 0, 0); pts = intArrayOf(0, n) }
            1, 2 -> {
                val p = if (j == 1) 3 else 4
                duParts[p][0] = n.toFloat(); duParts[p][1] = n.toFloat()
                duLink(p, p + 2, n, p + 2)
                pts = intArrayOf(n, p + 2, p + 4)
            }
            3, 4 -> {
                val p = j + 2                 // antebraço 5 ou 6
                duParts[p][0] = n.toFloat(); duParts[p][1] = n.toFloat(); duParts[p + 2][1] = n.toFloat()
                duLink(p, p + 2, n, p + 2)
                pts = intArrayOf(n, p + 2)
            }
            5, 6 -> {
                val p = j + 4                 // coxa 9 ou 10
                duParts[p][0] = n.toFloat(); duParts[p][1] = n.toFloat()
                duLink(p, p + 2, n, p + 2)
                pts = intArrayOf(n, p + 2, p + 4)
            }
            9 -> {
                duParts[1][0] = n.toFloat(); duParts[1][1] = n.toFloat()
                duLink(1, 2, 1, n); duLink(2, 3, n, 3); duLink(2, 4, n, 4)
                duLink(3, 9, 0, 0); duLink(4, 10, 0, 0); duLink(3, 10, 0, 0); duLink(4, 9, 0, 0)
                pts = intArrayOf(n, 1, 3, 4)
            }
            else -> {
                val p = j + 4                 // canela 11 ou 12
                duParts[p][0] = n.toFloat(); duParts[p][1] = n.toFloat(); duParts[p + 2][2] = n.toFloat()
                duLink(p, p + 2, n, p + 2)
                pts = intArrayOf(n, p + 2)
            }
        }
        duCutJ[j] = true
        duCutTime[j] = now
        // O pedaço pula para o lado.
        val side = if (j % 2 == 1) -0.014f else 0.014f
        for (i in pts) {
            duLoose[i] = true
            duQ[i * 3] -= vwRight[0] * side
            duQ[i * 3 + 1] -= vwRight[1] * side
            duQ[i * 3 + 2] -= 0.025f
        }
        if (j == 9) duLoose.fill(true)
        for (i in 0 until 40) duDrop(duP[n * 3], duP[n * 3 + 1], duP[n * 3 + 2], 3f)
        duShakeUntil = now + 300
        if (j == 9) duGuts(true)
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
    }

    /** Faces vermelhas onde a parte foi separada (dos dois lados do corte). */
    private fun duStump(part: Int, face: Int, i: Int, j: Int): Int {
        val joint = when {
            part == 0 && face == 5 -> 0
            part == 1 && face == 5 -> 9
            part == 2 && face == 4 -> 9
            part == 1 && face == 4 && i in 2..5 -> 0
            part == 1 && face == 2 && j >= 7 -> 2
            part == 1 && face == 3 && j >= 7 -> 1
            face == 5 && part in 3..6 -> part - 2
            face == 4 && part in 3..4 -> part
            face == 5 && part in 9..12 -> part - 4
            face == 4 && part in 9..10 -> part - 2
            part == 2 && face == 5 -> if (i < 4) 5 else 6
            else -> -1
        }
        return if (joint >= 0 && duCutJ[joint]) joint else -1
    }

    /** Soco forte repetido na cabeça: ela se desfaz em cubinhos. */
    private fun duExplode(now: Long) {
        if (!duCutJ[0]) duSever(0, now)
        duHeadGone = true
        duCutTime[0] = now
        val colors = intArrayOf(duShade(0xE0A878, 1f), duShade(0x4A2E1C, 1f), duBlood, duBlood)
        for (n in 0 until 90) {
            duDrop(duP[0], duP[1], duP[2], 3.6f)
            duDebC[(duDebNext + 159) % 160] = colors[n % 4]
        }
        for (n in 0 until 12) duOrgan(0, if (n % 2 == 0) 0xD9A0A8 else 0xC98892, 0.04f, -1, 0.07f)   // miolos
        duShakeUntil = now + 450
    }

    // ---- Órgãos em voxel ----
    private val duOrg = FloatArray(48 * 7)    // posição, posição anterior, tamanho
    private val duOrgC = IntArray(48)
    private val duOrgL = IntArray(48)         // -1 solto, >= 0 preso no anterior, <= -2 preso no corpo
    private var duOrgN = 0
    private var duRope = false
    private var duSpilled = false

    private fun duOrgan(p: Int, color: Int, size: Float, link: Int, spread: Float) {
        if (duOrgN >= 48) return
        val a = duOrgN * 7
        for (k in 0..2) {
            duOrg[a + k] = duP[p * 3 + k] + (Math.random().toFloat() - 0.5f) * 0.06f
            duOrg[a + 3 + k] = duOrg[a + k] - (Math.random().toFloat() - 0.5f) * spread
        }
        duOrg[a + 6] = size
        duOrgC[duOrgN] = color
        duOrgL[duOrgN++] = link
    }

    /** Barriga aberta solta o intestino; corte ao meio solta o resto. */
    private fun duGuts(full: Boolean) {
        if (!duRope) {
            duRope = true
            for (n in 0 until 22) duOrgan(2, if (n % 2 == 0) 0xD9808C else 0xC4626F, 0.034f,
                if (n == 0) -4 else duOrgN - 1, 0.02f)
        }
        if (full && !duSpilled) {
            duSpilled = true
            duOrgan(1, 0x8C0A18, 0.065f, -1, 0.05f)                      // coração
            duOrgan(2, 0x6B2218, 0.085f, -1, 0.04f)                      // fígado
            for (n in 0..1) duOrgan(1, 0xD98A96, 0.075f, -1, 0.05f)      // pulmões
            duOrgan(2, 0xC9707A, 0.07f, -1, 0.04f)                       // estômago
        }
    }

    private fun duStepOrgans(dt: Float) {
        for (n in 0 until duOrgN) {
            val a = n * 7
            for (k in 0..2) {
                val v = (duOrg[a + k] - duOrg[a + 3 + k]) * 0.98f
                duOrg[a + 3 + k] = duOrg[a + k]
                duOrg[a + k] += v
            }
            duOrg[a + 2] -= 9.8f * dt * dt
        }
        repeat(4) {
            for (n in 0 until duOrgN) {
                val a = n * 7
                val link = duOrgL[n]
                if (link <= -2) for (k in 0..2) duOrg[a + k] = duP[(-link - 2) * 3 + k]
                else if (link >= 0) {
                    val b = link * 7
                    val dx = duOrg[a] - duOrg[b]
                    val dy = duOrg[a + 1] - duOrg[b + 1]
                    val dz = duOrg[a + 2] - duOrg[b + 2]
                    val d = sqrt(dx * dx + dy * dy + dz * dz)
                    if (d > 0.04f) {
                        val c = (d - 0.04f) / d * 0.5f
                        duOrg[a] -= dx * c; duOrg[a + 1] -= dy * c; duOrg[a + 2] -= dz * c
                        duOrg[b] += dx * c; duOrg[b + 1] += dy * c; duOrg[b + 2] += dz * c
                    }
                }
                val floor = -VW_EYE_H + duOrg[a + 6] / 2f
                if (duOrg[a + 2] < floor) {
                    duOrg[a + 2] = floor
                    duOrg[a + 3] += (duOrg[a] - duOrg[a + 3]) * 0.3f
                    duOrg[a + 4] += (duOrg[a + 1] - duOrg[a + 4]) * 0.3f
                }
            }
        }
    }

    private fun duDrawOrgans() {
        for (n in (0 until duOrgN).sortedByDescending { duDepth(duOrg[it * 7], duOrg[it * 7 + 1], duOrg[it * 7 + 2]) }) {
            val a = n * 7
            val h = duOrg[a + 6] / 2f
            for (axis in 0..2) {
                val sign = if (duOrg[a + axis] > 0f) -1f else 1f    // face virada para a câmera
                val quad = Array(4) { q ->
                    val v = floatArrayOf(duOrg[a], duOrg[a + 1], duOrg[a + 2])
                    v[axis] += h * sign
                    v[(axis + 1) % 3] += if (q == 1 || q == 2) h else -h
                    v[(axis + 2) % 3] += if (q >= 2) h else -h
                    v
                }
                duAddQuad(quad, duShade(duOrgC[n], if (axis == 2) 1.15f else if (axis == 1) 0.95f else 0.7f))
            }
        }
    }

    private fun duDrop(x: Float, y: Float, z: Float, spread: Float) {
        val a = duDebNext * 7
        duDeb[a] = x; duDeb[a + 1] = y; duDeb[a + 2] = z
        duDeb[a + 3] = (Math.random().toFloat() - 0.5f) * spread
        duDeb[a + 4] = (Math.random().toFloat() - 0.5f) * spread
        duDeb[a + 5] = Math.random().toFloat() * spread
        duDeb[a + 6] = 1.6f
        duDebC[duDebNext] = duBlood
        duDebNext = (duDebNext + 1) % 160
    }

    private fun duAddScreen(color: Int, vararg p: Float) {
        if (duQuadN >= 3000) return
        for (n in 0 until 8) duQuad[duQuadN * 8 + n] = p[n]
        duQuadId[duQuadN] = -1
        duQuadC[duQuadN++] = color
    }

    private val duA3 = floatArrayOf(0f, -1f, 0f)  // eixo da lâmina (x direita, y baixo, z para longe)
    private val duU3 = floatArrayOf(1f, 0f, 0f)   // largura da lâmina

    /** Orientação 3D da faca: direção na tela + profundidade dos pontos reais da mão. */
    private fun duTilt(ax: Float, ay: Float, za: Float, ux: Float, uy: Float, zu: Float, fresh: Boolean) {
        val k = if (fresh) 1f else 0.4f
        fun aim(v: FloatArray, x: Float, y: Float, z: Float) {
            val flat = sqrt(1f - min(0.9f, z * z)) / hypot(x, y).coerceAtLeast(1f)
            v[0] += (x * flat - v[0]) * k
            v[1] += (y * flat - v[1]) * k
            v[2] += (z - v[2]) * k
            duNorm(v)
        }
        aim(duA3, ax, ay, za.coerceIn(-0.9f, 0.9f))
        aim(duU3, ux, uy, zu.coerceIn(-0.9f, 0.9f))
        val dot = duA3[0] * duU3[0] + duA3[1] * duU3[1] + duA3[2] * duU3[2]
        for (n in 0..2) duU3[n] -= duA3[n] * dot
        if (duNorm(duU3) < 0.05f) { duU3[0] = -duA3[1]; duU3[1] = duA3[0]; duU3[2] = 0f; duNorm(duU3) }
    }

    /** Faca em voxel 3D: cada cubinho tem as 6 faces; desenha só as de fora, de trás para a frente. */
    private fun duDrawKnife() {
        val c = duKC
        val a = duA3
        val u = duU3
        val t = floatArrayOf(a[1] * u[2] - a[2] * u[1], a[2] * u[0] - a[0] * u[2], a[0] * u[1] - a[1] * u[0])
        val cells = HashMap<Triple<Int, Int, Int>, Int>()
        for (n in -3..1) for (m in 0..1) for (d in 0..1) cells[Triple(n, m, d)] = if ((n + m) % 2 == 0) 0x5A3720 else 0x7A4E2E
        for (m in -1..2) for (d in 0..1) cells[Triple(2, m, d)] = 0x50535C
        for (n in 3..11) for (m in 0..1) {
            if (n == 11 && m == 1) continue
            val bloody = duBloody && n >= 7 && (n + m) % 2 == 0
            cells[Triple(n, m, 0)] = if (bloody) 0x960810 else if (m == 0) 0x9AA2AE else 0xE4E9F2
        }
        val faces = ArrayList<Pair<Float, Pair<Int, FloatArray>>>()
        val axes = arrayOf(a, u, t)
        for ((cell, color) in cells) {
            val (n, m, d) = cell
            val blade = n >= 3
            // centro e meias medidas do cubinho (a lâmina é mais fina que o cabo)
            val pos = floatArrayOf(n * c, (m - 0.5f) * c, if (blade) 0f else (d - 0.5f) * c)
            val half = floatArrayOf(c / 2f, c / 2f, if (blade) c * 0.22f else c / 2f)
            for (axis in 0 until 3) for (sign in intArrayOf(-1, 1)) {
                val near = Triple(n + if (axis == 0) sign else 0, m + if (axis == 1) sign else 0, d + if (axis == 2) sign else 0)
                if (cells.containsKey(near)) continue
                val nz = axes[axis][2] * sign
                if (nz >= 0f) continue                       // face virada para trás
                val p = FloatArray(8)
                var depth = 0f
                for ((q, corner) in listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).withIndex()) {
                    val l = pos.copyOf()
                    l[axis] += half[axis] * sign
                    l[(axis + 1) % 3] += half[(axis + 1) % 3] * corner.first
                    l[(axis + 2) % 3] += half[(axis + 2) % 3] * corner.second
                    val x = a[0] * l[0] + u[0] * l[1] + t[0] * l[2]
                    val y = a[1] * l[0] + u[1] * l[1] + t[1] * l[2]
                    val z = a[2] * l[0] + u[2] * l[1] + t[2] * l[2]
                    val persp = 1f / (1f + z / (c * 40f)).coerceAtLeast(0.5f)
                    p[q * 2] = duKX + x * persp
                    p[q * 2 + 1] = duKY + y * persp
                    depth += z
                }
                val light = 0.55f - nz * 0.45f - axes[axis][1] * sign * 0.25f
                faces.add(depth to (duShade(color, light) to p))
            }
        }
        faces.sortByDescending { it.first }
        for (f in faces) duAddScreen(f.second.first, *f.second.second)
    }

    private fun duTarget(i: Int, k: Int): Float {
        val x = duRest[i * 3]
        val y = duRest[i * 3 + 1]
        return when (k) {
            0 -> duBX + duSX * x - duSY * y
            1 -> duBY + duSY * x + duSX * y
            else -> -VW_EYE_H + duRest[i * 3 + 2]
        }
    }

    private fun duReset() {
        var hx = vwFwd[0]
        var hy = vwFwd[1]
        val l = hypot(hx, hy)
        if (l < 0.1f) { hx = 0f; hy = 1f } else { hx /= l; hy /= l }
        duBX = hx * 2.2f
        duBY = hy * 2.2f
        duSX = hy
        duSY = -hx
        for (i in 0 until 15) for (k in 0..2) { duP[i * 3 + k] = duTarget(i, k); duQ[i * 3 + k] = duP[i * 3 + k] }
        duMuscle = 1f
        duDownUntil = 0L
        duHeld.fill(-1)
        duHeal()
        duArmed = false
        duInit = true
    }

    private fun duDepth(x: Float, y: Float, z: Float) = x * vwFwd[0] + y * vwFwd[1] + z * vwFwd[2]
    private fun duScrX(x: Float, y: Float, z: Float) = vwCX + vwFocal * (x * vwRight[0] + y * vwRight[1] + z * vwRight[2]) / duDepth(x, y, z)
    private fun duScrY(x: Float, y: Float, z: Float) = vwCY - vwFocal * (x * vwUp[0] + y * vwUp[1] + z * vwUp[2]) / duDepth(x, y, z)

    /** Ponto do boneco mais perto de (px, py) na tela, dentro do alcance da mão. -1 = nenhum. */
    private fun duPick(px: Float, py: Float, size: Float): Int {
        var best = -1
        var bestD = 1f
        for (i in 0 until duN) {
            val x = duP[i * 3]
            val y = duP[i * 3 + 1]
            val z = duP[i * 3 + 2]
            val d = duDepth(x, y, z)
            if (d < 0.3f) continue
            val reach = (if (i <= 2) 0.20f else 0.11f) * vwFocal / d + size * 0.35f
            val r = hypot(duScrX(x, y, z) - px, duScrY(x, y, z) - py) / reach
            if (r < bestD) { bestD = r; best = i }
        }
        return best
    }

    private fun stepDummy(iw: Float, ih: Float) {
        val now = SystemClock.uptimeMillis()
        if (!duInit) { duReset(); duLast = now }
        val dt = ((now - duLast) / 1000f).coerceIn(0.001f, 0.033f)
        duLast = now

        // Músculo: depois de cair ele espera e se levanta onde está.
        if (duDown()) duMuscle = 0f
        else if (now > duDownUntil && duHeld.all { it < 0 || duLoose[it] }) {
            if (duMuscle <= 0.001f) {
                val l = hypot(duP[6], duP[7]).coerceAtLeast(0.01f)
                val k = l.coerceIn(1.3f, 3.2f) / l
                duBX = duP[6] * k
                duBY = duP[7] * k
            }
            duMuscle = min(1f, duMuscle + 0.5f * dt)
        }
        // Empurrado para longe do lugar: dá um passo atrás.
        if (duMuscle > 0.6f && hypot(duP[6] - duBX, duP[7] - duBY) > 0.2f) {
            duBX += (duP[6] - duBX) * 3f * dt
            duBY += (duP[7] - duBY) * 3f * dt
        }

        val m = duMuscle
        val damp = if (m > 0.05f) 1f - 0.12f * m else 0.985f
        for (i in 0 until duN) {
            val m = if (duLoose[i] || i >= 15) 0f else duMuscle
            val damp = if (m > 0.05f) 1f - 0.12f * m else 0.985f
            val rate = if (i >= 9) 14f else if (i == 2) 10f else if (i <= 4) 8f else 5f
            val spring = 1f - exp(-rate * dt * m * m)
            for (k in 0..2) {
                val a = i * 3 + k
                val v = (duP[a] - duQ[a]) * damp
                duQ[a] = duP[a]
                duP[a] += v
                if (k == 2) duP[a] -= 9.8f * dt * dt * (1f - m)
                if (spring > 0f) duP[a] += (duTarget(i, k) - duP[a]) * spring
            }
        }

        duHands(iw, ih, now, dt)

        // Ossos e chão.
        repeat(6) {
            var j = 0
            while (j < duLinks.size) {
                val a = duLinks[j] * 3
                val b = duLinks[j + 1] * 3
                val rx = duRest[b] - duRest[a]
                val ry = duRest[b + 1] - duRest[a + 1]
                val rz = duRest[b + 2] - duRest[a + 2]
                val len = sqrt(rx * rx + ry * ry + rz * rz)
                val dx = duP[b] - duP[a]
                val dy = duP[b + 1] - duP[a + 1]
                val dz = duP[b + 2] - duP[a + 2]
                val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
                val stiff = if (duLinks[j] == 0 && duLinks[j + 1] != 1) 0.08f else 0.5f
                val c = (d - len) / d * stiff
                duP[a] += dx * c; duP[a + 1] += dy * c; duP[a + 2] += dz * c
                duP[b] -= dx * c; duP[b + 1] -= dy * c; duP[b + 2] -= dz * c
                j += 2
            }
            for (i in 0 until duN) {
                val a = i * 3
                val floor = -VW_EYE_H + if (i == 0) 0.13f else 0.08f
                if (duP[a + 2] < floor) {
                    duP[a + 2] = floor
                    duQ[a] += (duP[a] - duQ[a]) * 0.15f
                    duQ[a + 1] += (duP[a + 1] - duQ[a + 1]) * 0.15f
                }
            }
        }

        for (n in 0 until 160) {
            val a = n * 7
            if (duDeb[a + 6] <= 0f) continue
            duDeb[a + 6] -= dt
            duDeb[a + 5] -= 7f * dt
            for (k in 0..2) duDeb[a + k] += duDeb[a + 3 + k] * dt
            if (duDeb[a + 2] < -VW_EYE_H + 0.03f) {
                duDeb[a + 2] = -VW_EYE_H + 0.03f
                duDeb[a + 5] *= -0.4f
                duDeb[a + 3] *= 0.8f
                duDeb[a + 4] *= 0.8f
                if (duDebC[n] == duBlood) {
                    val m3 = (duStainN % 150) * 3
                    duStain[m3] = duDeb[a]; duStain[m3 + 1] = duDeb[a + 1]
                    duStain[m3 + 2] = 0.02f + (n % 4) * 0.01f
                    duStainN++
                    duDeb[a + 6] = 0f
                }
            }
        }
        duStepOrgans(dt)
        duBuild()
    }

    /** Mãos: empurrão (devagar), tapa (aberta e rápida), soco (fechada e rápida) e agarrar (fechar em cima dele). */
    private fun duHands(iw: Float, ih: Float, now: Long, dt: Float) {
        var h = 0
        // Quem segura a faca é a mão mais perto de onde ela estava.
        val hands = (result?.landmarks() ?: emptyList()).filter { it.size >= 21 }.take(MAX_HANDS)
        var holder = -1
        if (duArmed) holder = hands.indices.minByOrNull { n ->
            val p = hands[n]
            hypot((p[0].x() + p[9].x()) / 2f * iw - duKX, (p[0].y() + p[9].y()) / 2f * ih - duKY)
        } ?: -1
        for (hand in hands) {
            fun x(k: Int) = hand[k].x() * iw
            fun y(k: Int) = hand[k].y() * ih
            fun fromWrist(k: Int) = hypot(x(k) - x(0), y(k) - y(0))
            val px = (x(0) + x(5) + x(9) + x(17)) / 4f
            val py = (y(0) + y(5) + y(9) + y(17)) / 4f
            val size = fromWrist(9).coerceAtLeast(10f)
            var folded = 0
            for (tip in intArrayOf(8, 12, 16, 20)) if (fromWrist(tip) < fromWrist(tip - 2) * 1.1f) folded++
            val fist = folded >= 3
            val fresh = now - duSeen[h] > 200 || hypot(px - duHX[h], py - duHY[h]) > size * 3f
            duVX[h] = if (fresh) 0f else duVX[h] * 0.4f + (px - duHX[h]) / dt * 0.6f
            duVY[h] = if (fresh) 0f else duVY[h] * 0.4f + (py - duHY[h]) / dt * 0.6f
            val speed = hypot(duVX[h], duVY[h]) / size      // em "tamanhos de mão" por segundo
            val closedNow = fist && !duFist[h] && !fresh
            duHX[h] = px; duHY[h] = py; duSeen[h] = now; duFist[h] = fist
            // Profundidade: compara o tamanho da mão na imagem com o tamanho real dela.
            val world = result?.worldLandmarks()?.getOrNull(h)
            var seenPx = 0f
            var seenM = 0f
            val pairs = intArrayOf(0,5, 0,9, 0,17, 5,17)
            if (world != null && world.size >= 21) for (n in pairs.indices step 2) {
                val a = pairs[n]
                val b = pairs[n + 1]
                seenPx += hypot(x(a) - x(b), y(a) - y(b))
                seenM += hypot(world[a].x() - world[b].x(), world[a].y() - world[b].y())
            }
            val dist = if (seenPx > 1f && seenM > 0.01f) max(iw, ih) * 0.75f * seenM / seenPx else 0f
            duDist[h] = if (fresh) dist else duDist[h] * 0.7f + dist * 0.3f
            val reach = duDist[h] >= duRangeM[duRange] - (if (duReach[h] && !fresh) 0.04f else 0f)
            duReach[h] = reach

            val pinch = hypot(x(4) - x(8), y(4) - y(8)) < size * (if (duPinch[h]) 0.45f else 0.3f)
            val tapped = pinch && !duPinch[h]
            duPinch[h] = pinch
            if (tapped && duMenuTap((x(4) + x(8)) / 2f, (y(4) + y(8)) / 2f, px, py)) { h++; continue }
            if (h == holder) {
                duHeld[h] = -1
                var za = 0f
                var zu = 0f
                if (world != null && world.size >= 21) {
                    fun slope(p: Int, q: Int): Float {
                        val dx = world[p].x() - world[q].x()
                        val dy = world[p].y() - world[q].y()
                        val dz = world[p].z() - world[q].z()
                        return dz / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
                    }
                    za = slope(5, 17)
                    zu = slope(9, 0)
                }
                duTilt(x(5) - x(17), y(5) - y(17), za, x(9) - x(0), y(9) - y(0), zu, now - duKnifeSeen > 200)
                duKnife(x(5) - x(17), y(5) - y(17), px, py, size, now, dt, duReach[h])
                h++
                continue
            }

            val held = duHeld[h]
            if (held >= 0) {
                if (fist) duOpenAt[h] = 0L else if (duOpenAt[h] == 0L) duOpenAt[h] = now
                if (!fist && now - duOpenAt[h] > 150) {
                    duHeld[h] = -1
                    duDownUntil = now + 1500
                } else {
                    val d = duHeldD[h] * (duHeldS[h] / size).coerceIn(0.6f, 1.6f)
                    val r = (px - vwCX) * d / vwFocal
                    val u = -(py - vwCY) * d / vwFocal
                    for (k in 0..2) duP[held * 3 + k] = vwFwd[k] * d + vwRight[k] * r + vwUp[k] * u
                    if (!duLoose[held]) duMuscle = 0f
                }
            } else if (reach && closedNow && speed < 2.5f && duPick(px, py, size) >= 0) {
                val i = duPick(px, py, size)
                duHeld[h] = i
                duHeldD[h] = duDepth(duP[i * 3], duP[i * 3 + 1], duP[i * 3 + 2])
                duHeldS[h] = size
                duOpenAt[h] = 0L
                if (!duLoose[i]) duMuscle = 0f
            } else if (reach && speed > 0.6f) {
                var i = duPick(px, py, size)
                if (i < 0) i = duPick(x(9), y(9), size)
                if (i < 0) i = duPick(x(12), y(12), size)
                val strong = speed >= 3f
                if (i >= 0 && (!strong || now - duHitAt[h] > 300)) {
                    val d = duDepth(duP[i * 3], duP[i * 3 + 1], duP[i * 3 + 2])
                    val r = duVX[h] * d / vwFocal
                    val u = -duVY[h] * d / vwFocal
                    val away = hypot(r, u) * 0.5f          // todo golpe também empurra para trás
                    val v = FloatArray(3) { vwFwd[it] * away + vwRight[it] * r + vwUp[it] * u }
                    val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                    val gain = if (!strong) 0.5f else if (fist) 1.6f else 1.1f
                    val cap = min(1f, 5f / max(len * gain, 0.001f))
                    for (n in 0 until duN) {
                        val dx = duP[n * 3] - duP[i * 3]
                        val dy = duP[n * 3 + 1] - duP[i * 3 + 1]
                        val dz = duP[n * 3 + 2] - duP[i * 3 + 2]
                        val w = (1f - sqrt(dx * dx + dy * dy + dz * dz) / 0.6f).coerceAtLeast(0f)
                        for (k in 0..2) duQ[n * 3 + k] -= v[k] * gain * cap * w * (if (strong) dt else dt * 0.3f)
                    }
                    if (strong) {
                        duHitAt[h] = now
                        if (i == 0 && fist && !duHeadGone && ++duHeadHits >= 3) duExplode(now)
                        if (fist || speed > 7f) {
                            duMuscle = 0f
                            duDownUntil = now + 2500
                            duBurst(i, v)
                        } else {
                            duMuscle = min(duMuscle, 0.4f)
                        }
                    }
                }
            }
            h++
        }
        for (k in 0 until MAX_HANDS) if (duHeld[k] >= 0 && now - duSeen[k] > 400) { duHeld[k] = -1; duDownUntil = now + 1500 }
    }

    private fun duBurst(i: Int, v: FloatArray) {
        val col = if (i == 0) Color.rgb(224, 168, 120) else if (i >= 9) Color.rgb(59, 99, 160) else Color.rgb(200, 53, 59)
        for (n in 0 until 12) {
            val a = duDebNext * 7
            for (k in 0..2) {
                duDeb[a + k] = duP[i * 3 + k]
                duDeb[a + 3 + k] = v[k] * 0.3f + (((n * 37 + k * 53) % 17) - 8) * 0.15f
            }
            duDeb[a + 5] += 1.5f
            duDeb[a + 6] = 1.4f
            duDebC[duDebNext] = col
            duDebNext = (duDebNext + 1) % 160
        }
    }

    // Partes: ponto de origem, eixo (de, até), início e fim no eixo, meia largura, fundo (trás, frente), cubos (l, a, f).
    private val duParts = arrayOf(
        floatArrayOf(0f,1f,0f, -.11f,.16f, .135f,-.135f,.135f, 8f,8f,8f),
        floatArrayOf(2f,2f,1f, .02f,.50f, .20f,-.11f,.11f, 8f,10f,4f),
        floatArrayOf(2f,2f,1f, -.08f,.02f, .19f,-.105f,.105f, 8f,2f,4f),
        floatArrayOf(3f,3f,5f, -.04f,.28f, .055f,-.055f,.055f, 2f,5f,2f),
        floatArrayOf(4f,4f,6f, -.04f,.28f, .055f,-.055f,.055f, 2f,5f,2f),
        floatArrayOf(5f,5f,7f, 0f,.26f, .05f,-.05f,.05f, 2f,5f,2f),
        floatArrayOf(6f,6f,8f, 0f,.26f, .05f,-.05f,.05f, 2f,5f,2f),
        floatArrayOf(7f,5f,7f, 0f,.10f, .045f,-.03f,.03f, 2f,2f,1f),
        floatArrayOf(8f,6f,8f, 0f,.10f, .045f,-.03f,.03f, 2f,2f,1f),
        floatArrayOf(9f,9f,11f, 0f,.41f, .08f,-.085f,.085f, 3f,7f,3f),
        floatArrayOf(10f,10f,12f, 0f,.41f, .08f,-.085f,.085f, 3f,7f,3f),
        floatArrayOf(11f,11f,13f, 0f,.38f, .075f,-.075f,.075f, 3f,7f,3f),
        floatArrayOf(12f,12f,14f, 0f,.38f, .075f,-.075f,.075f, 3f,7f,3f),
        floatArrayOf(13f,13f,11f, -.09f,.04f, .085f,-.08f,.14f, 3f,2f,4f),
        floatArrayOf(14f,14f,12f, -.09f,.04f, .085f,-.08f,.14f, 3f,2f,4f))

    private fun duColor(part: Int, face: Int, i: Int, j: Int, k: Int): Int {
        val skin = 0xE0A878
        val red = 0xC8353B
        val dred = 0x9C252D
        val jean = 0x3B63A0
        val hair = 0x4A2E1C
        return when (part) {
            0 -> when {
                face == 4 || (face == 1 && j >= 2) || ((face == 2 || face == 3) && (j >= 6 || (k <= 2 && j >= 3))) -> hair
                face == 0 && (j == 7 || (j == 6 && i < 5)) -> hair
                face == 0 && j == 4 && (i == 1 || i == 2 || i == 5 || i == 6) -> 0x23232B
                face == 0 && j == 1 && (i == 3 || i == 4) -> 0x8C4A3C
                else -> skin
            }
            1 -> if (face == 0 && j >= 6 && (i == 2 || i == 5)) 0xEEEEEA else if (j == 0 || (face == 0 && j in 2..4 && i in 1..6)) dred else red
            2, 9, 10, 11, 12 -> jean
            3, 4 -> red
            5, 6 -> if (j == 4) dred else red
            7, 8 -> skin
            else -> if (j == 0) 0x9A9A96 else 0xEEEEEA
        }
    }

    private fun duShade(c: Int, f: Float) = Color.rgb(
        min(255, (((c shr 16) and 255) * f).toInt()), min(255, (((c shr 8) and 255) * f).toInt()), min(255, ((c and 255) * f).toInt()))

    private fun duAddQuad(c: Array<FloatArray>, color: Int) {
        if (duQuadN >= 3000 || c.any { duDepth(it[0], it[1], it[2]) < 0.15f }) return
        for (n in 0 until 4) {
            duQuad[duQuadN * 8 + n * 2] = duScrX(c[n][0], c[n][1], c[n][2])
            duQuad[duQuadN * 8 + n * 2 + 1] = duScrY(c[n][0], c[n][1], c[n][2])
        }
        duQuadId[duQuadN] = duCurId
        duQuadC[duQuadN++] = color
    }

    private fun duNorm(v: FloatArray): Float {
        val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (l > 0.0001f) for (k in 0..2) v[k] /= l
        return l
    }

    /** Monta os quadradinhos de todas as partes, da mais longe para a mais perto (uma vez para os dois olhos). */
    private fun duBuild() {
        duQuadN = 0
        duCurId = -1
        val now = SystemClock.uptimeMillis()
        val floorZ = -VW_EYE_H + 0.005f
        for (n in 0 until min(duStainN, 150)) {
            val x = duStain[n * 3]
            val y = duStain[n * 3 + 1]
            val r = duStain[n * 3 + 2]
            duAddQuad(arrayOf(floatArrayOf(x - r, y - r, floorZ), floatArrayOf(x + r, y - r, floorZ),
                floatArrayOf(x + r, y + r, floorZ), floatArrayOf(x - r, y + r, floorZ)), duShade(0x6E060B, 1f))
        }
        for (j in 0 until 10) {
            if (!duCutJ[j]) continue
            val p = if (j == 0) 0 else intArrayOf(1, 3, 4, 5, 6, 9, 10, 11, 12, 2)[j]
            if (duP[p * 3 + 2] > floorZ + 0.45f) continue
            val r = 0.04f + 0.2f * min(1f, (now - duCutTime[j]) / 6000f)
            for ((ox, oy, k) in listOf(Triple(0f, 0f, 1f), Triple(0.8f, 0.4f, 0.6f), Triple(-0.6f, -0.7f, 0.5f))) {
                val x = duP[p * 3] + ox * r
                val y = duP[p * 3 + 1] + oy * r
                val h = r * k
                duAddQuad(arrayOf(floatArrayOf(x - h, y - h, floorZ), floatArrayOf(x + h, y - h, floorZ),
                    floatArrayOf(x + h, y + h, floorZ), floatArrayOf(x - h, y + h, floorZ)), duShade(0x5C040A, 1f))
            }
        }
        val order = duParts.indices.sortedByDescending { n ->
            val o = duParts[n][0].toInt() * 3
            val e = duParts[n][2].toInt() * 3
            var d = 0f
            for (k in 0..2) { val c = if (n == 2 || n >= 13) duP[o + k] else (duP[o + k] + duP[e + k]) / 2f; d += c * c }
            d
        }
        for (part in order) {
            if (part == 0 && duHeadGone) continue
            val q = duParts[part]
            val o = q[0].toInt() * 3
            val u = FloatArray(3) { duP[q[2].toInt() * 3 + it] - duP[q[1].toInt() * 3 + it] }
            duNorm(u)
            val ref = if (part == 2 || part >= 9) 9 else 3
            val s = FloatArray(3) { duP[(ref + 1) * 3 + it] - duP[ref * 3 + it] }
            val dot = s[0] * u[0] + s[1] * u[1] + s[2] * u[2]
            for (k in 0..2) s[k] -= u[k] * dot
            if (duNorm(s) < 0.02f) { s[0] = duSX; s[1] = duSY; s[2] = 0f }
            val f = floatArrayOf(s[1] * u[2] - s[2] * u[1], s[2] * u[0] - s[0] * u[2], s[0] * u[1] - s[1] * u[0])
            val nc = q[8].toInt()
            val nv = q[9].toInt()
            val nd = q[10].toInt()
            // a, b, c vão de 0 a 1 na largura, altura e fundo da caixa.
            fun at(a: Float, b: Float, c: Float) = FloatArray(3) { k ->
                duP[o + k] + s[k] * (a * 2f - 1f) * q[5] + u[k] * (q[3] + (q[4] - q[3]) * b) + f[k] * (q[6] + (q[7] - q[6]) * c)
            }
            // Braços e pernas apontam para baixo: vira o "fundo" para a frente continuar sendo a frente.
            if (part in 3..12) for (k in 0..2) f[k] = -f[k]
            for (face in 0 until 6) {
                val axis = if (face < 2) f else if (face < 4) s else u
                val sign = if (face == 0 || face == 2 || face == 4) 1f else -1f
                val end = if (sign > 0f) 1f else 0f
                val cols = if (face == 2 || face == 3) nd else nc
                val rows = if (face >= 4) nd else nv
                fun pt(a: Float, b: Float) = if (face < 2) at(a, b, end) else if (face < 4) at(end, b, a) else at(a, end, b)
                val mid = pt(0.5f, 0.5f)
                if ((axis[0] * mid[0] + axis[1] * mid[1] + axis[2] * mid[2]) * sign >= 0f) continue
                val nz = axis[2] * sign
                val light = if (nz > 0.6f) 1.15f else if (nz < -0.6f) 0.55f else if (face == 0) 1f else 0.72f
                duAddQuad(arrayOf(pt(0f, 0f), pt(1f, 0f), pt(1f, 1f), pt(0f, 1f)), duShade(duColor(part, face, 0, 0, 0), light * 0.7f))
                for (col in 0 until cols) for (row in 0 until rows) {
                    val i = if (face == 2) nc - 1 else if (face == 3) 0 else col
                    val j = if (face == 4) nv - 1 else if (face == 5) 0 else row
                    val k = if (face == 0) nd - 1 else if (face == 1) 0 else if (face < 4) col else row
                    val a0 = (col + 0.05f) / cols
                    val a1 = (col + 0.95f) / cols
                    val b0 = (row + 0.05f) / rows
                    val b1 = (row + 0.95f) / rows
                    val jitter = 1f + (((i * 7 + j * 13 + k * 5) % 5) - 2) * 0.02f
                    val id = ((part * 6 + face) * 10 + col) * 10 + row
                    var color = duColor(part, face, i, j, k)
                    val hurt = duDmg[id]
                    if (hurt > 0) {
                        // 1º corte rasga a roupa e mostra a pele; o 2º (ou corte na pele) sangra.
                        if (hurt == 1 && color != 0xE0A878 && color != 0x4A2E1C) color = 0xE0A878
                        else {
                            color = if ((col + row) % 2 == 0) 0x960810 else 0x6E060B
                            duBloody = true
                            val age = now - duCutAt[id]
                            if (age < 4000 && Math.random() < (if (age < 150) 0.65 else 0.02)) {
                                val w = pt((a0 + a1) / 2f, (b0 + b1) / 2f)
                                duDrop(w[0], w[1], w[2], if (age < 150) 2.0f else 0.25f)
                            }
                        }
                    }
                    val stump = duStump(part, face, i, j)
                    if (stump >= 0) {
                        color = if ((col + row) % 2 == 0) 0xB0121A else 0x7A070D
                        val since = now - duCutTime[stump]
                        // jorro em pulsos por alguns segundos
                        if (since < 5000 && since % 700 < 260 && Math.random() < 0.09) {
                            val w = pt((a0 + a1) / 2f, (b0 + b1) / 2f)
                            duDrop(w[0], w[1], w[2], 2.2f)
                        }
                    }
                    // osso no meio do corte e costelas no peito aberto
                    if ((stump >= 0 && face >= 4 && col == cols / 2 && row == rows / 2) ||
                        (part == 1 && face == 0 && hurt >= 2 && j % 2 == 0 && i in 1..6)) color = 0xE8DFC8
                    duCurId = id
                    duAddQuad(arrayOf(pt(a0, b0), pt(a1, b0), pt(a1, b1), pt(a0, b1)), duShade(color, light * jitter))
                    duCurId = -1
                }
            }
        }
        for (n in 0 until 160) {
            val a = n * 7
            if (duDeb[a + 6] <= 0f) continue
            val c = arrayOf(floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f), floatArrayOf(1f, 1f), floatArrayOf(-1f, 1f))
            duAddQuad(Array(4) { p -> FloatArray(3) { k -> duDeb[a + k] + (vwRight[k] * c[p][0] + vwUp[k] * c[p][1]) * (if (duDebC[n] == duBlood) 0.012f else 0.022f) } }, duShade(duDebC[n], 1f))
        }
        duDrawOrgans()
        if (duArmed && now - duKnifeSeen < 300) duDrawKnife()
    }

    private fun drawDummyPanel(canvas: Canvas) {
        if (!virtualWorld || !duInit) return
        val shake = duShakeUntil - SystemClock.uptimeMillis()
        canvas.save()
        if (shake > 0) {
            canvas.translate((Math.random().toFloat() - 0.5f) * panelH * 0.03f, (Math.random().toFloat() - 0.5f) * panelH * 0.03f)
        }
        for (n in 0 until duQuadN) {
            val a = n * 8
            duPath.rewind()
            duPath.moveTo(duQuad[a], duQuad[a + 1])
            for (k in 1 until 4) duPath.lineTo(duQuad[a + k * 2], duQuad[a + k * 2 + 1])
            duPath.close()
            duPaint.color = duQuadC[n]
            canvas.drawPath(duPath, duPaint)
        }
        canvas.restore()
        if (shake > 0) {
            fillPaint.color = Color.argb((shake / 6).toInt().coerceIn(0, 70), 190, 0, 10)
            canvas.drawRect(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, fillPaint)
        }
        val now = SystemClock.uptimeMillis()
        var reaching = false
        for (h in 0 until MAX_HANDS) {
            if (now - duSeen[h] > 300) continue
            if (duReach[h]) reaching = true
            // Bolinha na mão: verde = alcança o boneco.
            fillPaint.color = if (duReach[h]) Color.argb(230, 70, 220, 120) else Color.argb(150, 150, 150, 160)
            canvas.drawCircle(duHX[h], duHY[h], panelH * 0.018f, fillPaint)
        }
        for (n in 0..2) {
            val b = duBtn(n)
            rect.set(b[0], b[1], b[2], b[3])
            fillPaint.color = if (n == 0 && duArmed) Color.argb(220, 70, 120, 220) else Color.argb(170, 20, 24, 34)
            canvas.drawRoundRect(rect, panelH * 0.03f, panelH * 0.03f, fillPaint)
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.color = Color.WHITE
            thinPaint.textSize = panelH * 0.038f
            val cx = (b[0] + b[2]) / 2f
            if (n == 0) {
                canvas.drawText("ARMAS", cx, b[1] - panelH * 0.015f, thinPaint)
                val u = (b[2] - b[0]) / 12f
                val cy = b[1] + (b[3] - b[1]) * 0.42f
                duPaint.color = duShade(0x6E4528, 1f)
                canvas.drawRect(cx - 4f * u, cy - u * 0.8f, cx - u, cy + u * 0.8f, duPaint)
                duPaint.color = duShade(0x45474F, 1f)
                canvas.drawRect(cx - u, cy - u * 1.6f, cx, cy + u * 1.6f, duPaint)
                duPaint.color = duShade(0xDDE3EC, 1f)
                canvas.drawRect(cx, cy - u * 0.8f, cx + 4f * u, cy + u * 0.8f, duPaint)
                canvas.drawText("Faca", cx, b[3] - panelH * 0.025f, thinPaint)
            } else canvas.drawText(if (n == 1) "Curar" else duRangeName[duRange], cx, (b[1] + b[3]) / 2f + panelH * 0.013f, thinPaint)
        }
        drawRobotCaption(canvas, if (duDown()) "Toque em Curar para recomeçar" else if (duMuscle < 0.7f) "Ele já levanta…" else if (!reaching) "Estique o braço para alcançar ele" else if (duArmed) "Passe a faca nele para cortar" else "Pinça em Faca para pegar, ou empurre e bata nele")
    }

    /** Desenho do cartão "Humano". */
    private fun drawDummyPreview(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        fun box(x0: Float, y0: Float, x1: Float, y1: Float, c: Int) {
            duPaint.color = duShade(c, 1f)
            canvas.drawRect(cx + x0 * s, cy + y0 * s, cx + x1 * s, cy + y1 * s, duPaint)
        }
        box(-2f, -6f, 2f, -2f, 0xE0A878)
        box(-2f, -6f, 2f, -5f, 0x4A2E1C)
        box(-4f, -2f, 4f, 3f, 0xC8353B)
        box(-2f, 3f, -0.2f, 6f, 0x3B63A0)
        box(0.2f, 3f, 2f, 6f, 0x3B63A0)
    }

    private fun drawRobotCaption(canvas: Canvas, text: String) {
        thinPaint.textAlign = Paint.Align.CENTER
        var ts = panelH * 0.040f
        thinPaint.textSize = ts
        val maxW = panelW * 0.94f
        val tw = thinPaint.measureText(text)
        if (tw > maxW) {
            ts *= maxW / tw
            thinPaint.textSize = ts
        }
        val w = thinPaint.measureText(text) + ts * 1.4f
        val h = ts * 1.9f
        val cx = panelLeft + panelW / 2f
        val cy = panelTop + panelH * 0.94f
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        fillPaint.color = Color.argb(170, 20, 24, 34)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, fillPaint)
        thinPaint.color = Color.WHITE
        canvas.drawText(text, cx, cy + ts * 0.34f, thinPaint)
    }

    /** O jogo do robô: o robô na sua frente, título e a legenda que diz o que fazer agora. */
    private fun drawRobotPanel(canvas: Canvas) {
        val bw = hudW()
        rect.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        canvas.save()
        canvas.clipRect(rect)
        drawRobotScene(canvas)
        canvas.restore()
        // Anel azul-claro nas mãos que fazem o sinal de paz (para ver que o app entendeu).
        for (h in 0 until MAX_HANDS) {
            if (robPeace[h]) canvas.drawCircle(robPalmX[h], robPalmY[h], max(robHandS[h] * 0.6f, 10f), robRingPaint)
        }
        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.color = Color.WHITE
        thinPaint.textSize = bw * 0.055f
        canvas.drawText("Robô (teste)", hudX(), hudY1(), thinPaint)
        val caption = when {
            robHeld >= 0 -> "Segurando a peça. Abra a pinça para soltar."
            robState == 0 && robActive -> "✌✌ Afaste: mão esquerda para a esquerda, direita para a direita."
            robState == 0 -> "✌✌ Faça o sinal com as DUAS mãos (indicador + médio) e afaste."
            robActive -> "✌✌ Volte as mãos para onde estavam para montar."
            else -> "Desmontado! Pegue as peças com a pinça • para montar: ✌✌ e junte as mãos."
        }
        drawRobotCaption(canvas, caption)
        thinPaint.color = Color.WHITE
    }

    /** Desenho do cartão "Robô": um robozinho azul (cabeça branca, olhos, antena). s = tamanho de referência. */
    private fun drawRobotPreview(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        fillPaint.color = Color.rgb(150, 156, 170)
        rect.set(cx - s * 0.05f, cy - s * 1.55f, cx + s * 0.05f, cy - s * 1.05f)
        canvas.drawRect(rect, fillPaint)
        fillPaint.color = Color.rgb(239, 68, 68)
        canvas.drawCircle(cx, cy - s * 1.6f, s * 0.15f, fillPaint)
        fillPaint.color = Color.rgb(176, 182, 196)
        canvas.drawCircle(cx - s * 1.02f, cy - s * 0.02f, s * 0.25f, fillPaint)
        canvas.drawCircle(cx + s * 1.02f, cy - s * 0.02f, s * 0.25f, fillPaint)
        fillPaint.color = Color.rgb(82, 88, 100)
        rect.set(cx - s * 0.52f, cy + s * 0.70f, cx - s * 0.12f, cy + s * 1.18f)
        canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, fillPaint)
        rect.set(cx + s * 0.12f, cy + s * 0.70f, cx + s * 0.52f, cy + s * 1.18f)
        canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, fillPaint)
        fillPaint.color = Color.rgb(30, 144, 240)
        rect.set(cx - s * 0.80f, cy - s * 0.36f, cx + s * 0.80f, cy + s * 0.76f)
        canvas.drawRoundRect(rect, s * 0.24f, s * 0.24f, fillPaint)
        fillPaint.color = Color.rgb(64, 224, 240)
        canvas.drawCircle(cx, cy + s * 0.2f, s * 0.21f, fillPaint)
        fillPaint.color = Color.rgb(240, 244, 250)
        rect.set(cx - s * 0.64f, cy - s * 1.12f, cx + s * 0.64f, cy - s * 0.46f)
        canvas.drawRoundRect(rect, s * 0.2f, s * 0.2f, fillPaint)
        fillPaint.color = Color.rgb(64, 224, 240)
        canvas.drawCircle(cx - s * 0.26f, cy - s * 0.79f, s * 0.11f, fillPaint)
        canvas.drawCircle(cx + s * 0.26f, cy - s * 0.79f, s * 0.11f, fillPaint)
    }

    /** Menu de configurações: título, três abas (Mão, Menu e Mundo) e cartões para escolher. */
    private fun drawSettings(canvas: Canvas) {
        val bw = panelW
        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.textSize = bw * 0.055f
        canvas.drawText("Configurações", panelLeft + bw * 0.05f, panelTop + panelH * 0.20f, thinPaint)

        // Abas.
        val tabNames = arrayOf("Mão", "Menu", "Mundo")
        val tr = tabH / 2f
        for (t in 0 until TAB_COUNT) {
            rect.set(tabL[t], tabT, tabL[t] + tabW, tabT + tabH)
            val on = settingsTab == t
            fillPaint.color = if (on) Color.argb(150, 67, 160, 71) else Color.argb(80, 120, 126, 140)
            canvas.drawRoundRect(rect, tr, tr, fillPaint)
            if (tabTouch[t]) {
                fillPaint.color = Color.argb(60, 255, 255, 255)
                canvas.drawRoundRect(rect, tr, tr, fillPaint)
            }
            if (grabbed == SET_TAB && tabHeld == t) {
                canvas.drawRoundRect(rect, tr, tr, pressRingPaint)
            } else {
                canvas.drawRoundRect(rect, tr, tr, glassRingPaint)
            }
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.textSize = bw * 0.047f
            canvas.drawText(tabNames[t], tabL[t] + tabW / 2f, tabT + tabH * 0.71f, thinPaint)
        }

        // Cartões.
        val radius = gap * 1.2f
        val names = when (settingsTab) {
            0 -> arrayOf("Normal", "Meta Quest", "", "", "")
            1 -> arrayOf("Janela", "Barra", "Arco", "Coluna", "Pulso")
            else -> arrayOf("Câmera", "Mundo virtual", "", "", "")
        }
        for (o in 0 until optCount()) {
            rect.set(optL[o], optT, optL[o] + optW, optT + optH)
            val selected = when (settingsTab) {
                0 -> handStyle == o
                1 -> menuLayout == LAYOUT_ORDER[o]
                else -> virtualWorld == (o == 1)
            }
            fillPaint.color = if (selected) Color.argb(120, 67, 160, 71) else Color.argb(90, 110, 116, 130)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
            if (optTouch[o]) {
                fillPaint.color = Color.argb(60, 255, 255, 255)
                canvas.drawRoundRect(rect, radius, radius, fillPaint)
            }
            if (grabbed == SET_OPT && optHeld == o) {
                canvas.drawRoundRect(rect, radius, radius, pressRingPaint)
            } else {
                pinchPaint.color = if (selected) iconColors[SETTINGS_ICON] else Color.argb(100, 255, 255, 255)
                canvas.drawRoundRect(rect, radius, radius, pinchPaint)
                pinchPaint.color = Color.YELLOW
            }

            val cx = optL[o] + optW / 2f
            val cy = optT + optH * 0.38f
            val sz = optH * 0.22f
            if (settingsTab == 0) {
                // Mini desenho de um dedo no estilo.
                val x0 = cx - sz
                val y0 = cy + sz * 0.6f
                val x1 = cx
                val y1 = cy - sz * 0.2f
                val x2 = cx + sz
                val y2 = cy - sz * 0.8f
                if (o == STYLE_QUEST) {
                    questPaint.style = Paint.Style.STROKE
                    questPaint.color = QUEST_RIM
                    questPaint.strokeWidth = sz * 0.75f
                    canvas.drawLine(x0, y0, x1, y1, questPaint)
                    canvas.drawLine(x1, y1, x2, y2, questPaint)
                    questPaint.color = QUEST_BODY
                    questPaint.strokeWidth = sz * 0.55f
                    canvas.drawLine(x0, y0, x1, y1, questPaint)
                    canvas.drawLine(x1, y1, x2, y2, questPaint)
                } else {
                    canvas.drawLine(x0, y0, x1, y1, linePaint)
                    canvas.drawLine(x1, y1, x2, y2, linePaint)
                    canvas.drawCircle(x0, y0, sz * 0.16f, pointPaint)
                    canvas.drawCircle(x1, y1, sz * 0.16f, pointPaint)
                    canvas.drawCircle(x2, y2, sz * 0.16f, pointPaint)
                }
            } else if (settingsTab == 2) {
                drawWorldCard(canvas, o, cx, cy, sz)
            } else {
                // Mini desenho do menu: janela com 4 apps, ou bolinhas em fileira, em arco ou em coluna.
                val lay = LAYOUT_ORDER[o]
                fillPaint.color = Color.argb(235, 255, 255, 255)
                if (lay == LAYOUT_WRIST) {
                    // Um relógio de pulso: duas tiras e um mostrador com os três ícones.
                    val fw = sz * 0.95f
                    val fh = sz * 0.52f
                    fillPaint.color = Color.argb(140, 255, 255, 255)
                    rect.set(cx - fw * 0.30f, cy - fh - sz * 0.45f, cx + fw * 0.30f, cy + fh + sz * 0.45f)
                    canvas.drawRoundRect(rect, fw * 0.12f, fw * 0.12f, fillPaint)
                    fillPaint.color = Color.argb(235, 255, 255, 255)
                    rect.set(cx - fw, cy - fh, cx + fw, cy + fh)
                    canvas.drawRoundRect(rect, fh * 0.5f, fh * 0.5f, fillPaint)
                    for (k in -1..1) {
                        fillPaint.color = iconColors[k + 1]
                        canvas.drawCircle(cx + k * fw * 0.5f, cy, fh * 0.30f, fillPaint)
                    }
                } else if (lay == LAYOUT_GRID) {
                    val q = sz * 0.56f
                    for (a in 0..1) {
                        for (b in 0..1) {
                            val x = cx + (if (a == 0) -q * 1.1f else q * 0.1f)
                            val y = cy + (if (b == 0) -q * 1.1f else q * 0.1f)
                            rect.set(x, y, x + q, y + q)
                            canvas.drawRoundRect(rect, q * 0.3f, q * 0.3f, fillPaint)
                        }
                    }
                } else {
                    val rr = sz * 0.30f
                    for (k in 0 until 4) {
                        val t = k - 1.5f
                        val px: Float
                        val py: Float
                        when (lay) {
                            LAYOUT_ARC -> {
                                px = cx + t * sz * 0.5f
                                py = cy - sz * 0.45f * (1f - (t * t) / 2.25f) + sz * 0.1f
                            }
                            LAYOUT_VERTICAL -> {
                                px = cx
                                py = cy + t * sz * 0.58f
                            }
                            else -> {
                                px = cx + t * sz * 0.5f
                                py = cy
                            }
                        }
                        canvas.drawCircle(px, py, rr * 0.8f, fillPaint)
                    }
                }
            }

            // Nome.
            thinPaint.textAlign = Paint.Align.CENTER
            if (settingsTab == 2 && o == 1) {
                thinPaint.textSize = bw * 0.043f
                canvas.drawText(names[o], cx, optT + optH * 0.80f, thinPaint)
                thinPaint.textSize = bw * 0.031f
                thinPaint.color = Color.rgb(255, 214, 120)
                canvas.drawText("(experimental)", cx, optT + optH * 0.94f, thinPaint)
                thinPaint.color = Color.WHITE
            } else {
                thinPaint.textSize = bw * (if (optCount() >= 5) 0.036f else 0.043f)
                canvas.drawText(names[o], cx, optT + optH * 0.90f, thinPaint)
            }
        }
        if (settingsTab == 2) {
            // Crédito do modelo da mão 3D (licença CC BY 4.0).
            thinPaint.textAlign = Paint.Align.LEFT
            thinPaint.textSize = bw * 0.026f
            thinPaint.color = Color.argb(170, 255, 255, 255)
            canvas.drawText("Mão 3D: Hand (low poly), scribbletoad (CC BY 4.0)", panelLeft + bw * 0.05f, optT - panelH * 0.035f, thinPaint)
            thinPaint.color = Color.WHITE
        }
    }

    /** Desenha (imagem opcional +) menu + barra + esqueleto dentro de uma região da tela. */
    private fun drawRegion(
        canvas: Canvas,
        left: Float,
        regionWidth: Float,
        regionHeight: Float,
        bmp: Bitmap?,
        iw: Float,
        ih: Float,
        eye: Float = 0f
    ) {
        // Mesma regra de encaixe do PreviewView (FIT_CENTER), dentro da região.
        val scale = min(regionWidth / iw, regionHeight / ih)
        val offsetX = left + (regionWidth - iw * scale) / 2f
        val offsetY = (regionHeight - ih * scale) / 2f

        if (virtualWorld) {
            // Mundo virtual: no lugar da imagem da câmera, o chão quadriculado no escuro.
            if (sceneReady) {
                canvas.save()
                canvas.translate(offsetX, offsetY)
                canvas.scale(scale, scale)
                canvas.clipRect(0f, 0f, iw, ih)
                drawVirtualFloor(canvas)
                canvas.restore()
            }
        } else if (bmp != null) {
            frameRect.set(offsetX, offsetY, offsetX + iw * scale, offsetY + ih * scale)
            canvas.drawBitmap(bmp, null, frameRect, framePaint)
        }

        if (sceneReady) {
            canvas.save()
            canvas.translate(offsetX, offsetY)
            canvas.scale(scale, scale)
            // Profundidade: o menu encolhe/cresce em volta da barra; no VR Box cada olho vê o menu um pouco
            // deslocado (perto = olho esquerdo para a direita, longe = para a esquerda), o que dá a sensação 3D.
            canvas.translate(DEPTH_PARALLAX * iw * (dScale - 1f) * eye, 0f)
            canvas.translate(pvX, pvY)
            canvas.scale(dScale, dScale)
            canvas.translate(-pvX, -pvY)
            drawPanel(canvas)
            if (!isTableOpen() && (menuLayout != LAYOUT_WRIST || wristVis > 0.01f)) {
                val homeTilt = menuLayout == LAYOUT_GRID && beginTilt(canvas, barLeft, barTop, barLeft + barW, barTop + barH)
                val fade = menuLayout == LAYOUT_WRIST && wristVis < 0.995f
                if (fade) {
                    val padF = barGap * 4f
                    canvas.saveLayerAlpha(
                        barLeft - padF, barTop - padF, barLeft + barW + padF, barTop + barH + padF * 1.5f,
                        (255f * wristVis).toInt().coerceIn(0, 255)
                    )
                }
                drawBar(canvas)
                for (i in 0 until ICON_SHOWN) drawIcon(canvas, i)
                if (fade) canvas.restore()
                if (homeTilt) canvas.restore()
            }
            drawPopover(canvas)
            // Anel amarelo no ponto onde a pinça está fechada.
            for (p in 0 until pinchCount) {
                canvas.drawCircle(pinchX[p], pinchY[p], max(iconS * 0.25f, 8f), pinchPaint)
            }
            canvas.restore()
            if (SystemClock.uptimeMillis() < depthShowUntil) {
                depthPaint.textSize = ih * scale * 0.06f
                val label = "Distância: " + String.format("%.1f", effZ).replace('.', ',') + " m"
                canvas.drawText(label, offsetX + iw * scale / 2f, offsetY + ih * scale * 0.1f, depthPaint)
            }
        }

        if (virtualWorld && vhNT > 0) {
            // Mundo virtual: a mão 3D no lugar do esqueleto.
            for (h in 0 until vhCount) {
                val idx = vhHandIdx[h]
                if (openMenu == SHOOT_MENU && idx < MAX_HANDS && gunHeld == idx && gunOn[idx]) drawPistol(canvas, idx, scale, offsetX, offsetY)
                drawVirtualHand(canvas, h, scale, offsetX, offsetY)
            }
            return
        }

        val res = result ?: return
        var handIdx = 0
        for (hand in res.landmarks()) {
            val myIdx = handIdx++
            if (hand.size < 21) continue
            for (k in 0 until 21) {
                lmX[k] = hand[k].x() * iw * scale + offsetX
                lmY[k] = hand[k].y() * ih * scale + offsetY
            }
            if (openMenu == SHOOT_MENU && myIdx < MAX_HANDS && gunHeld == myIdx && gunOn[myIdx]) drawPistol(canvas, myIdx, scale, offsetX, offsetY)
            if (handStyle == STYLE_QUEST) drawQuestHand(canvas) else drawNormalHand(canvas)
        }
    }

    /** Estilo normal: linhas brancas e pontos azuis. */
    private fun drawNormalHand(canvas: Canvas) {
        HandLandmarker.HAND_CONNECTIONS.forEach { connection ->
            canvas.drawLine(
                lmX[connection.start()], lmY[connection.start()],
                lmX[connection.end()], lmY[connection.end()],
                linePaint
            )
        }
        for (k in 0 until 21) {
            canvas.drawCircle(lmX[k], lmY[k], 9f, pointPaint)
        }
    }

    /** Estilo Meta Quest: mão cheia, translúcida, com borda clara e um pontinho branco no indicador. */
    private fun drawQuestHand(canvas: Canvas) {
        val hs = hypot(lmX[WRIST] - lmX[MIDDLE_MCP], lmY[WRIST] - lmY[MIDDLE_MCP])
        if (hs < 4f) return
        val rim = hs * 0.035f

        // Tudo é desenhado opaco numa camada e a camada inteira fica translúcida (sem escurecer onde se cruza).
        canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), QUEST_ALPHA)
        for (pass in 0..1) {
            val extra = if (pass == 0) rim * 2f else 0f    // 1ª passada: borda clara; 2ª: corpo
            questPaint.color = if (pass == 0) QUEST_RIM else QUEST_BODY

            // Palma da mão.
            questPaint.style = Paint.Style.FILL_AND_STROKE
            questPaint.strokeWidth = hs * 0.12f + extra
            palmPath.reset()
            palmPath.moveTo(lmX[0], lmY[0])
            palmPath.lineTo(lmX[1], lmY[1])
            palmPath.lineTo(lmX[5], lmY[5])
            palmPath.lineTo(lmX[9], lmY[9])
            palmPath.lineTo(lmX[13], lmY[13])
            palmPath.lineTo(lmX[17], lmY[17])
            palmPath.close()
            canvas.drawPath(palmPath, questPaint)

            // Dedos: polegar (1 a 4), indicador (5 a 8), médio, anelar e mindinho. Afinam até a ponta.
            questPaint.style = Paint.Style.STROKE
            for (f in 0 until 5) {
                val base = 1 + f * 4
                var w = hs * (if (f == 0) 0.19f else if (f == 4) 0.15f else 0.17f)
                for (k in 0 until 3) {
                    questPaint.strokeWidth = w + extra
                    canvas.drawLine(lmX[base + k], lmY[base + k], lmX[base + k + 1], lmY[base + k + 1], questPaint)
                    w *= 0.9f
                }
            }
        }
        canvas.restore()

        // Pontinho branco na ponta do indicador (é ele que encosta nos ícones).
        fillPaint.color = Color.WHITE
        canvas.drawCircle(lmX[INDEX_TIP], lmY[INDEX_TIP], hs * 0.05f, fillPaint)
    }

    /** Barrinha branca (alça) usada para mover a barra ou um menu. */
    private fun drawHandle(canvas: Canvas, cx: Float, cy: Float, w: Float, state: Int) {
        val h = if (state == 0) handleH else handleH * 1.8f
        fillPaint.color = if (state == 2) Color.YELLOW else Color.WHITE
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, fillPaint)
    }

    private fun withAlpha(c: Int, a: Int): Int = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    /** Sombra suave embaixo de uma janela flutuante (vários retângulos arredondados, cada vez mais leves). */
    private fun drawShadow(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float) {
        for (k in 6 downTo 1) {
            val e = k * gap * 0.34f
            rect.set(l - e * 0.7f, t - e * 0.5f + gap * 0.9f, r + e * 0.7f, b + e + gap * 0.9f)
            fillPaint.color = Color.argb(6 + (6 - k) * 2, 0, 0, 0)
            canvas.drawRoundRect(rect, radius + e, radius + e, fillPaint)
        }
    }

    /**
     * Vidro fosco: sombra, fundo (a câmera desfocada, no modo VR Box), uma cor clara e translúcida,
     * brilho em cima e uma borda clara.
     */
    private fun drawGlass(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, radius: Float, shadow: Boolean, strong: Boolean = false) {
        if (shadow) drawShadow(canvas, l, t, r, b, radius)
        rect.set(l, t, r, b)
        val blur = blurBmp
        if (blur != null && imgW > 1f) {
            glassPath.reset()
            glassPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(glassPath)
            frameRect.set(0f, 0f, imgW, imgH)
            canvas.drawBitmap(blur, null, frameRect, framePaint)
            canvas.restore()
        }
        fillPaint.color = Color.argb(66, 12, 16, 26)        // escurece um pouco: as letras brancas continuam legíveis
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        if (strong) {
            fillPaint.color = Color.argb(120, 14, 18, 28)   // lista do •••: mais escura, para ler por cima de outras coisas
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
        }
        fillPaint.color = Color.argb(62, 238, 243, 252)     // cor clara do vidro
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
        rect.set(l + radius * 0.35f, t + 2f, r - radius * 0.35f, t + (b - t) * 0.28f)
        fillPaint.color = Color.argb(26, 255, 255, 255)     // brilho de cima
        canvas.drawRoundRect(rect, radius * 0.8f, radius * 0.8f, fillPaint)
        rect.set(l, t, r, b)
        canvas.drawRoundRect(rect, radius, radius, glassRingPaint)
    }

    /**
     * Começa um grupo inclinado: a janela fica levemente virada para quem olha (o lado de fora, que está
     * mais perto, cresce um pouco). Devolve false se não inclinou (então não chame restore).
     */
    private fun beginTilt(canvas: Canvas, l: Float, t: Float, r: Float, b: Float): Boolean {
        if (imgW <= 1f) return false
        val cx = (l + r) / 2f
        val ang = ((cx - imgW / 2f) / (imgW / 2f)).coerceIn(-1f, 1f) * TILT_MAX
        if (abs(ang) < 0.012f) return false
        val cy = (t + b) / 2f
        val dist = (r - l) * 2.2f
        val sn = sin(ang)
        val cs = cos(ang)
        for (k in 0 until 4) {
            val x = if (k == 0 || k == 3) l else r
            val y = if (k < 2) t else b
            val dx = x - cx
            val z = dx * sn                       // positivo = mais perto de quem olha
            val sc = dist / (dist - z)
            tiltSrc[k * 2] = x
            tiltSrc[k * 2 + 1] = y
            tiltDst[k * 2] = cx + dx * cs * sc
            tiltDst[k * 2 + 1] = cy + (y - cy) * sc
        }
        tiltMatrix.setPolyToPoly(tiltSrc, 0, tiltDst, 0, 4)
        canvas.save()
        canvas.concat(tiltMatrix)
        return true
    }

    /** Botão ••• em cima da janela (abre a lista de opções). */
    private fun drawPill(canvas: Canvas, w: Int) {
        val cx = pillCX[w]
        val cy = pillCY[w]
        val on = pillTouch[w] || popFor == w
        rect.set(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
        fillPaint.color = Color.argb(if (on) 150 else 105, 30, 36, 48)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, fillPaint)
        canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, glassRingPaint)
        fillPaint.color = Color.WHITE
        for (k in -1..1) canvas.drawCircle(cx + k * pillH * 0.52f, cy, pillH * 0.12f, fillPaint)
        if (grabbed == PILL && pillHeld == w) canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, pressRingPaint)
    }

    /** Bolinha que fecha o menu (aparece um × quando o dedo encosta). */
    private fun drawCloseDot(canvas: Canvas) {
        fillPaint.color = Color.argb(if (dotTouch) 200 else 120, 245, 248, 255)
        canvas.drawCircle(dotCX, dotCY, dotR, fillPaint)
        canvas.drawCircle(dotCX, dotCY, dotR, glassRingPaint)
        if (dotTouch || grabbed == DOT) {
            val k = dotR * 0.42f
            arrowPaint.strokeWidth = max(dotR * 0.2f, 1.5f)
            canvas.drawLine(dotCX - k, dotCY - k, dotCX + k, dotCY + k, arrowPaint)
            canvas.drawLine(dotCX - k, dotCY + k, dotCX + k, dotCY - k, arrowPaint)
        }
        if (grabbed == DOT) canvas.drawCircle(dotCX, dotCY, dotR * 1.25f, pressRingPaint)
    }

    private val popItemsHome = arrayOf("Centralizar", "Ajustes")
    private val popItemsPanel = arrayOf("Centralizar", "Fechar")

    /** Lista de opções do botão •••. */
    private fun drawPopover(canvas: Canvas) {
        if (popFor < 0) return
        val items = if (popFor == 0) popItemsHome else popItemsPanel
        val rad = gap * 1.4f
        drawGlass(canvas, popL, popT, popL + popW, popT + popRowH * 2f, rad, true, true)
        thinPaint.textAlign = Paint.Align.LEFT
        thinPaint.textSize = iconS * 0.23f
        for (it in 0..1) {
            val y0 = popT + it * popRowH
            if (popTouch[it] || (grabbed == POP && popHeld == it)) {
                rect.set(popL + gap * 0.3f, y0 + gap * 0.25f, popL + popW - gap * 0.3f, y0 + popRowH - gap * 0.25f)
                fillPaint.color = Color.argb(if (grabbed == POP) 90 else 55, 255, 255, 255)
                canvas.drawRoundRect(rect, rad * 0.7f, rad * 0.7f, fillPaint)
            }
            canvas.drawText(items[it], popL + gap * 1.2f, y0 + popRowH * 0.64f, thinPaint)
        }
        fillPaint.color = Color.argb(60, 255, 255, 255)
        canvas.drawRect(popL + gap, popT + popRowH - 1f, popL + popW - gap, popT + popRowH + 1f, fillPaint)
    }

    /** Barra de vidro: a janela inicial (grade de apps), um comprimido (horizontal/vertical) ou uma faixa curva (arco). */
    private fun drawBar(canvas: Canvas) {
        if (menuLayout == LAYOUT_WRIST) {
            // Pulseira de vidro com os três ícones (sem barrinha: ela anda junto com o pulso).
            drawGlass(canvas, barLeft, barTop, barLeft + barW, barTop + barH, min(barW, barH) / 2f, true)
            return
        }
        if (menuLayout == LAYOUT_GRID) {
            drawGlass(canvas, barLeft, barTop, barLeft + barW, barTop + barH, min(barW, barH) * 0.14f, true)
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.textSize = iconS * 0.32f
            canvas.drawText("Início", barLeft + barW / 2f, barTop + iconS * 0.40f, thinPaint)
            drawPill(canvas, 0)
            drawHandle(canvas, handleCX, handleCY, handleW, handleState)
            return
        }
        if (menuLayout == LAYOUT_ARC) {
            val w = iconS + 2f * gap * 0.8f
            rect.set(arcCX - arcR, arcCY - arcR, arcCX + arcR, arcCY + arcR)
            val start = -90f - ARC_SPREAD
            val sweep = 2f * ARC_SPREAD
            bandPaint.strokeWidth = w + 5f
            bandPaint.color = Color.argb(95, 255, 255, 255)
            canvas.drawArc(rect, start, sweep, false, bandPaint)      // borda clara
            bandPaint.strokeWidth = w
            bandPaint.color = Color.argb(115, 18, 22, 32)
            canvas.drawArc(rect, start, sweep, false, bandPaint)      // vidro escuro
            bandPaint.strokeWidth = w * 0.42f
            bandPaint.color = Color.argb(22, 255, 255, 255)
            val inner = arcR + w * 0.18f
            rect.set(arcCX - inner, arcCY - inner, arcCX + inner, arcCY + inner)
            canvas.drawArc(rect, start, sweep, false, bandPaint)      // reflexo
        } else {
            drawGlass(canvas, barLeft, barTop, barLeft + barW, barTop + barH, min(barW, barH) / 2f, true)
        }

        // Barrinha branca embaixo: serve para mover a barra.
        drawHandle(canvas, handleCX, handleCY, handleW, handleState)
    }

    /** Menu aberto: janela de vidro que abre e fecha suavemente, levemente inclinada para quem olha. */
    private fun drawPanel(canvas: Canvas) {
        val m = shownMenu
        if (m == NONE) return
        if (isTableMenu(m)) {
            // Jogos de mesa: a mesa aparece direto na frente de você (sem janela de vidro, sem barrinhas).
            if (m == GAME_ICON) drawGame(canvas)
            if (m == SHOOT_MENU) drawShootPanel(canvas)
            if (m == PHYS_MENU) drawPhysPanel(canvas)
            if (m == ROBOT_MENU) drawRobotPanel(canvas)
            if (m == DUMMY_MENU) drawDummyPanel(canvas)
            drawTableBack(canvas)
            return
        }
        val animated = !isWebMenu(m) && panelAnim < 0.999f
        if (animated) {
            val pad = gap * 3f
            canvas.saveLayerAlpha(
                panelLeft - pad, panelTop - pad * 1.5f, panelLeft + panelW + pad, panelTop + panelH + pad + gap * 3f,
                (255f * panelAnim).toInt().coerceIn(0, 255)
            )
            val sc = 0.88f + 0.12f * panelAnim
            val cx = panelLeft + panelW / 2f
            val cy = panelTop + panelH / 2f
            canvas.translate(cx, cy)
            canvas.scale(sc, sc)
            canvas.translate(-cx, -cy)
        }
        // O jogo e o YouTube têm toques precisos: ficam retos.
        val tilted = !isWebMenu(m) && m != GAME_ICON && m != SHOOT_MENU && m != PHYS_MENU && m != ROBOT_MENU &&
            beginTilt(canvas, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)

        val rad = gap * 2f
        rect.set(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        if (isVrWeb()) {
            // YouTube do modo VR Box: desenha o último quadro (ou preto, enquanto carrega).
            val webBmp = webFrame
            if (webBmp != null) {
                canvas.drawBitmap(webBmp, webSrc, rect, framePaint)
            } else {
                fillPaint.color = Color.BLACK
                canvas.drawRect(rect, fillPaint)
            }
            canvas.drawRoundRect(rect, rad, rad, glassRingPaint)
        } else if (isWebPanel()) {
            canvas.drawRoundRect(rect, rad, rad, glassRingPaint)
        } else {
            drawGlass(canvas, panelLeft, panelTop, panelLeft + panelW, panelTop + panelH, rad, true)
        }

        if (m == GAME_ICON) drawGame(canvas)
        if (m == SETTINGS_ICON) drawSettings(canvas)
        if (m == GAMES_ICON) drawGamesPanel(canvas)
        if (m == SHOOT_MENU) drawShootPanel(canvas)
        if (m == PHYS_MENU) drawPhysPanel(canvas)
        if (m == ROBOT_MENU) drawRobotPanel(canvas)

        if (windowUi()) {
            drawPill(canvas, 1)
            drawCloseDot(canvas)
        }
        // Barrinha branca embaixo do menu: serve para mover só este menu.
        drawHandle(canvas, pHandleCX, pHandleCY, pHandleW, pHandleState)
        drawCornerGrip(canvas)
        drawMicButton(canvas)
        drawVoiceLabel(canvas)

        if (tilted) canvas.restore()
        if (animated) canvas.restore()
    }

    /** Botão de microfone (ao lado da barrinha do YouTube): pinça rápida = falar o que quer buscar. */
    private fun drawMicButton(canvas: Canvas) {
        if (!micOn) return
        val st = voiceState
        val listening = st == 1
        val busy = st == 2
        val cx = micCX
        val cy = micCY
        val r = micR
        if (listening) {
            // Anel que pulsa enquanto ouve.
            val t = (SystemClock.uptimeMillis() % 1100L) / 1100f
            fillPaint.color = Color.argb(((1f - t) * 110f).toInt(), 255, 70, 70)
            canvas.drawCircle(cx, cy, r * (1.1f + t * 0.9f), fillPaint)
        }
        fillPaint.color = when {
            listening -> Color.argb(235, 235, 55, 55)
            busy -> Color.argb(215, 60, 120, 235)
            else -> Color.argb(if (micTouch) 215 else 140, 245, 248, 255)
        }
        canvas.drawCircle(cx, cy, r, fillPaint)
        canvas.drawCircle(cx, cy, r, glassRingPaint)
        // Desenho do microfone: corpo, arco em volta e pezinho.
        val ink = if (listening || busy) Color.WHITE else Color.argb(255, 25, 30, 42)
        fillPaint.color = ink
        val bw = r * 0.30f
        rect.set(cx - bw, cy - r * 0.55f, cx + bw, cy + r * 0.08f)
        canvas.drawRoundRect(rect, bw, bw, fillPaint)
        micPaint.color = ink
        micPaint.strokeWidth = max(r * 0.12f, 1.5f)
        rect.set(cx - r * 0.50f, cy - r * 0.42f, cx + r * 0.50f, cy + r * 0.36f)
        canvas.drawArc(rect, 15f, 150f, false, micPaint)
        canvas.drawLine(cx, cy + r * 0.36f, cx, cy + r * 0.62f, micPaint)
        canvas.drawLine(cx - r * 0.24f, cy + r * 0.62f, cx + r * 0.24f, cy + r * 0.62f, micPaint)
        if (grabbed == MIC_BTN) canvas.drawCircle(cx, cy, r * 1.25f, pressRingPaint)
    }

    /** Aviso da pesquisa por voz ("Ouvindo...", o que você falou, erros): uma etiqueta no pé do YouTube. */
    private fun drawVoiceLabel(canvas: Canvas) {
        if (!micOn || voiceState == 0) return
        val text = voiceText
        if (text.isEmpty()) return
        thinPaint.textAlign = Paint.Align.CENTER
        thinPaint.textSize = iconS * 0.26f
        val maxTextW = panelW * 0.86f
        var shown = text
        if (thinPaint.measureText(shown) > maxTextW) {
            while (shown.length > 3 && thinPaint.measureText("…" + shown) > maxTextW) shown = shown.substring(1)
            shown = "…" + shown
        }
        val tw = thinPaint.measureText(shown)
        val h = iconS * 0.50f
        val cx = panelLeft + panelW / 2f
        val cy = panelTop + panelH - h * 1.1f
        rect.set(cx - tw / 2f - gap * 1.6f, cy - h / 2f, cx + tw / 2f + gap * 1.6f, cy + h / 2f)
        fillPaint.color = when (voiceState) {
            1 -> Color.argb(200, 150, 28, 28)
            2 -> Color.argb(200, 30, 70, 150)
            else -> Color.argb(205, 24, 28, 38)
        }
        canvas.drawRoundRect(rect, h / 2f, h / 2f, fillPaint)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, glassRingPaint)
        thinPaint.color = Color.WHITE
        canvas.drawText(shown, cx, cy + thinPaint.textSize * 0.34f, thinPaint)
    }

    /** Cantinho de baixo à direita do menu: um arco em volta do canto. Pinça nele e arraste para aumentar ou diminuir. */
    private fun drawCornerGrip(canvas: Canvas) {
        if (!cornerOn) return
        val held = grabbed == PANEL_CORNER
        val crad = gap * 2f
        val cgr = crad + gap * 1.1f
        val ccx = panelLeft + panelW - crad
        val ccy = panelTop + panelH - crad
        rect.set(ccx - cgr, ccy - cgr, ccx + cgr, ccy + cgr)
        val w = if (held) gap * 0.8f else if (cornerTouch) gap * 0.62f else gap * 0.46f
        cornerPaint.strokeWidth = w + gap * 0.3f
        cornerPaint.color = Color.argb(90, 0, 0, 0)            // sombra fininha: o arco aparece também em fundo claro
        canvas.drawArc(rect, 12f, 66f, false, cornerPaint)
        cornerPaint.strokeWidth = w
        cornerPaint.color = if (held) Color.YELLOW else Color.argb(if (cornerTouch) 255 else 200, 255, 255, 255)
        canvas.drawArc(rect, 12f, 66f, false, cornerPaint)
        if (held && panelBaseW > 1f) {
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.textSize = iconS * 0.26f
            canvas.drawText((panelW / panelBaseW * 100f + 0.5f).toInt().toString() + "%", cornerCX - gap * 2.2f, cornerCY + gap * 2.6f, thinPaint)
        }
    }

    // ---------- mundo virtual (experimental): fundo escuro, chão quadriculado e a mão 3D ----------
    // Eixos do mundo (os mesmos do giroscópio do Android): x = leste, y = norte, z = cima. Você fica no ponto (0, 0, 0)
    // e o chão fica VW_EYE_H metros abaixo dos seus olhos. Só o giro da cabeça mexe a câmera (o chão "gira" em volta).
    private val vwFwd = FloatArray(3)          // para onde a câmera olha, nos eixos do mundo
    private val vwRight = FloatArray(3)        // direita da tela, nos eixos do mundo
    private val vwUp = FloatArray(3)           // cima da tela, nos eixos do mundo
    private var vwFocal = 1f
    private var vwCX = 0f
    private var vwCY = 0f
    private val vwLines = Array(VW_BANDS) { FloatArray(VW_MAX_SEGS * 4) }   // linhas do chão, separadas pela distância
    private val vwLineN = IntArray(VW_BANDS)
    private val vwFloorPath = Path()
    private var vwFloorOk = false
    private var vwShader: LinearGradient? = null
    private val vwCam = FloatArray(6)          // dois pontos na câmera (direita, cima, frente)
    private val vwPolyIn = FloatArray(24)      // polígono do chão (câmera), antes e depois de cortar no plano da frente
    private val vwPolyOut = FloatArray(24)
    private val vwFloorPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }
    private val vwLinePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
    }

    // Mão 3D (modelo "Hand (low poly)" de scribbletoad, CC BY 4.0). Os ossos acompanham os 21 pontos do MediaPipe.
    private var vhLoaded = false
    private var vhNV = 0                       // vértices do modelo (0 = não carregou)
    private var vhNT = 0                       // triângulos
    private val vhRest = FloatArray(63)        // os 21 pontos da mão no modelo (pose de descanso)
    private var vhPos = FloatArray(0)          // vértices na pose de descanso
    private var vhB1 = IntArray(0)             // osso principal de cada vértice
    private var vhB2 = IntArray(0)             // segundo osso (para dobrar macio nas juntas)
    private var vhW = FloatArray(0)            // peso do osso principal
    private var vhTri = IntArray(0)
    private var vhEdgeV = IntArray(0)          // arestas: 2 vértices e os 2 triângulos de cada lado (-1 = borda)
    private var vhEdgeT = IntArray(0)
    private var vhEdgeN = 0
    private val vhErInv = FloatArray(9)        // palma no descanso (invertida), para levar a palma até a sua
    private val vhBoneM = FloatArray(VH_BONES * 9)
    private val vhBoneO = FloatArray(VH_BONES * 3)   // começo de cada osso no descanso
    private val vhBoneC = FloatArray(VH_BONES * 3)   // começo de cada osso agora (na imagem)
    private val vhJ = FloatArray(63)           // os 21 pontos da mão agora (pixels da imagem; z na mesma escala do x)
    private val vhT9 = FloatArray(9)
    private var vhCount = 0                    // mãos prontas para desenhar neste quadro
    private val vhHandIdx = IntArray(VH_HANDS) // qual mão do MediaPipe cada uma é
    private var vhOut: Array<FloatArray> = emptyArray()
    private var vhVis: Array<BooleanArray> = emptyArray()
    private var vhCol: Array<IntArray> = emptyArray()
    private var vhOrd: Array<IntArray> = emptyArray()
    private var vhDepth = FloatArray(0)
    private var vhPaths: Array<Array<Path>> = emptyArray()
    private var vhEdgeK = IntArray(0)          // qual lado (0, 1 ou 2) a aresta é em cada um dos 2 triângulos
    private var vhRim: Array<IntArray> = emptyArray()   // por triângulo: quais lados têm contorno (1 bit por lado)
    private val vhOrdN = IntArray(VH_HANDS)
    private val vhBox = Array(VH_HANDS) { FloatArray(4) }
    private val vhTipX = FloatArray(VH_HANDS)
    private val vhTipY = FloatArray(VH_HANDS)
    private val vhTipR = FloatArray(VH_HANDS)
    private val vhFillPaint = Paint().apply {
        isAntiAlias = false                    // sem suavizar: os triângulos vizinhos se encaixam sem frestas
        style = Paint.Style.FILL
    }
    private val vhRimPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(236, 241, 252)
    }

    private var vwFlip = false             // true = a câmera do mundo virtual estava de cabeça para baixo (giro de 180°) e é corrigida

    /**
     * Prepara a câmera e o chão do mundo virtual para este quadro (uma vez só; os dois olhos usam o mesmo).
     * Com o 3D ligado (giroscópio, ou câmera + acelerômetro) a câmera segue a cabeça; sem ele, olha para a frente.
     * Se o "cima" da tela vier apontando para o chão, vira direita e cima (giro de 180°), para o chão ficar embaixo.
     */
    private fun prepareVirtualWorld(iw: Float, ih: Float) {
        val r = rot
        if (worldMode && r != null) {
            vwFwd[0] = -r[2]
            vwFwd[1] = -r[5]
            vwFwd[2] = -r[8]
            for (k in 0..2) {
                vwRight[k] = r[k * 3] * eRight[0] + r[k * 3 + 1] * eRight[1] + r[k * 3 + 2] * eRight[2]
                vwUp[k] = r[k * 3] * eUp[0] + r[k * 3 + 1] * eUp[1] + r[k * 3 + 2] * eUp[2]
            }
            // O "cima" da tela precisa apontar para o céu. Se aponta para o chão, a câmera está virada de cabeça para baixo.
            // Só troca quando está bem claro (não fica alternando quando você olha quase reto para baixo).
            val upZ = vwUp[2]
            if (!vwFlip && upZ < -0.35f) vwFlip = true
            else if (vwFlip && upZ > 0.35f) vwFlip = false
            if (vwFlip) {
                for (k in 0..2) {
                    vwRight[k] = -vwRight[k]
                    vwUp[k] = -vwUp[k]
                }
            }
        } else {
            vwFlip = false
            val p = VW_PITCH0
            vwFwd[0] = 0f
            vwFwd[1] = cos(p)
            vwFwd[2] = -sin(p)
            vwRight[0] = 1f
            vwRight[1] = 0f
            vwRight[2] = 0f
            vwUp[0] = 0f
            vwUp[1] = sin(p)
            vwUp[2] = cos(p)
        }
        vwFocal = focal(iw, ih)
        vwCX = iw / 2f
        vwCY = ih / 2f
        val fz = -VW_EYE_H

        // Linhas do chão: em pedaços, e cada pedaço vai para uma "faixa" de distância (mais longe = mais apagado).
        for (b in 0 until VW_BANDS) vwLineN[b] = 0
        val n = (VW_RADIUS / VW_CELL).toInt()
        val ext = n * VW_CELL
        val segs = n
        val segLen = 2f * ext / segs
        for (dir in 0..1) {
            for (k in -n..n) {
                val c = k * VW_CELL
                for (j in 0 until segs) {
                    val a = -ext + j * segLen
                    val b = a + segLen
                    val ax = if (dir == 0) c else a
                    val ay = if (dir == 0) a else c
                    val bx = if (dir == 0) c else b
                    val by = if (dir == 0) b else c
                    val d = hypot((ax + bx) / 2f, (ay + by) / 2f)
                    if (d >= VW_RADIUS) continue
                    val band = ((d / VW_RADIUS) * VW_BANDS).toInt().coerceIn(0, VW_BANDS - 1)
                    addFloorSegment(ax, ay, bx, by, fz, band)
                }
            }
        }

        // Chão: um quadrado grande cortado no plano da frente da câmera e preenchido com um degradê
        // (cinza escuro perto de você, preto lá longe).
        val corners = floatArrayOf(-VW_RADIUS, -VW_RADIUS, VW_RADIUS, -VW_RADIUS, VW_RADIUS, VW_RADIUS, -VW_RADIUS, VW_RADIUS)
        for (k in 0 until 4) {
            vwToCam(corners[k * 2], corners[k * 2 + 1], fz, vwCam, 0)
            vwPolyIn[k * 3] = vwCam[0]
            vwPolyIn[k * 3 + 1] = vwCam[1]
            vwPolyIn[k * 3 + 2] = vwCam[2]
        }
        var cnt = 0
        for (k in 0 until 4) {
            val k2 = (k + 1) % 4
            val pf = vwPolyIn[k * 3 + 2]
            val qf = vwPolyIn[k2 * 3 + 2]
            val pin = pf >= VW_NEAR
            val qin = qf >= VW_NEAR
            if (pin) {
                vwPolyOut[cnt * 3] = vwPolyIn[k * 3]
                vwPolyOut[cnt * 3 + 1] = vwPolyIn[k * 3 + 1]
                vwPolyOut[cnt * 3 + 2] = pf
                cnt++
            }
            if (pin != qin) {
                val t = (VW_NEAR - pf) / (qf - pf)
                vwPolyOut[cnt * 3] = vwPolyIn[k * 3] + (vwPolyIn[k2 * 3] - vwPolyIn[k * 3]) * t
                vwPolyOut[cnt * 3 + 1] = vwPolyIn[k * 3 + 1] + (vwPolyIn[k2 * 3 + 1] - vwPolyIn[k * 3 + 1]) * t
                vwPolyOut[cnt * 3 + 2] = VW_NEAR
                cnt++
            }
        }
        vwFloorPath.reset()
        vwFloorOk = cnt >= 3
        if (vwFloorOk) {
            for (k in 0 until cnt) {
                val f = vwPolyOut[k * 3 + 2]
                val sx = (vwCX + vwFocal * vwPolyOut[k * 3] / f).coerceIn(-OFFSCREEN, OFFSCREEN)
                val sy = (vwCY - vwFocal * vwPolyOut[k * 3 + 1] / f).coerceIn(-OFFSCREEN, OFFSCREEN)
                if (k == 0) vwFloorPath.moveTo(sx, sy) else vwFloorPath.lineTo(sx, sy)
            }
            vwFloorPath.close()
        }
        // Degradê: do chão perto de você (na direção em que você olha) até o chão lá longe.
        var hx = vwFwd[0]
        var hy = vwFwd[1]
        var hl = hypot(hx, hy)
        if (hl < 0.15f) {
            hx = vwUp[0]
            hy = vwUp[1]
            hl = hypot(hx, hy)
        }
        vwShader = null
        if (hl > 1e-4f) {
            hx /= hl
            hy /= hl
            vwToCam(hx * VW_FADE_NEAR, hy * VW_FADE_NEAR, fz, vwCam, 0)
            vwToCam(hx * VW_FADE_FAR, hy * VW_FADE_FAR, fz, vwCam, 3)
            if (vwCam[2] > VW_NEAR && vwCam[5] > VW_NEAR) {
                val x1 = vwCX + vwFocal * vwCam[0] / vwCam[2]
                val y1 = vwCY - vwFocal * vwCam[1] / vwCam[2]
                val x2 = vwCX + vwFocal * vwCam[3] / vwCam[5]
                val y2 = vwCY - vwFocal * vwCam[4] / vwCam[5]
                if (hypot(x2 - x1, y2 - y1) > 1f) {
                    vwShader = LinearGradient(x1, y1, x2, y2, VW_FLOOR_COLOR, Color.BLACK, Shader.TileMode.CLAMP)
                }
            }
        }
    }

    /** Ponto do mundo (em relação aos seus olhos) -> câmera: direita, cima e frente, em out[o..o+2]. */
    private fun vwToCam(x: Float, y: Float, z: Float, out: FloatArray, o: Int) {
        out[o] = x * vwRight[0] + y * vwRight[1] + z * vwRight[2]
        out[o + 1] = x * vwUp[0] + y * vwUp[1] + z * vwUp[2]
        out[o + 2] = x * vwFwd[0] + y * vwFwd[1] + z * vwFwd[2]
    }

    /** Um pedaço de linha do chão: corta o que fica atrás da câmera e guarda na faixa de distância `band`. */
    private fun addFloorSegment(ax: Float, ay: Float, bx: Float, by: Float, fz: Float, band: Int) {
        vwToCam(ax, ay, fz, vwCam, 0)
        vwToCam(bx, by, fz, vwCam, 3)
        var af = vwCam[2]
        var bf = vwCam[5]
        if (af < VW_NEAR && bf < VW_NEAR) return
        var ar = vwCam[0]
        var au = vwCam[1]
        var br = vwCam[3]
        var bu = vwCam[4]
        if (af < VW_NEAR) {
            val t = (VW_NEAR - af) / (bf - af)
            ar += (br - ar) * t
            au += (bu - au) * t
            af = VW_NEAR
        } else if (bf < VW_NEAR) {
            val t = (VW_NEAR - bf) / (af - bf)
            br += (ar - br) * t
            bu += (au - bu) * t
            bf = VW_NEAR
        }
        val n = vwLineN[band]
        if (n + 4 > VW_MAX_SEGS * 4) return
        val arr = vwLines[band]
        arr[n] = (vwCX + vwFocal * ar / af).coerceIn(-OFFSCREEN, OFFSCREEN)
        arr[n + 1] = (vwCY - vwFocal * au / af).coerceIn(-OFFSCREEN, OFFSCREEN)
        arr[n + 2] = (vwCX + vwFocal * br / bf).coerceIn(-OFFSCREEN, OFFSCREEN)
        arr[n + 3] = (vwCY - vwFocal * bu / bf).coerceIn(-OFFSCREEN, OFFSCREEN)
        vwLineN[band] = n + 4
    }

    /** Desenha o chão do mundo virtual (em pixels da imagem). No modo normal deixa um buraco onde fica a página da web. */
    private fun drawVirtualFloor(canvas: Canvas) {
        canvas.save()
        if (isWebPanel()) {
            rect.set(screenX(panelLeft), screenY(panelTop), screenX(panelLeft + panelW), screenY(panelTop + panelH))
            clipOut(canvas, rect)
        }
        if (vwFloorOk) {
            val sh = vwShader
            if (sh != null) {
                vwFloorPaint.shader = sh
            } else {
                vwFloorPaint.shader = null
                vwFloorPaint.color = Color.rgb(14, 14, 16)
            }
            canvas.drawPath(vwFloorPath, vwFloorPaint)
            vwFloorPaint.shader = null
        }
        vwLinePaint.strokeWidth = VW_LINE_W
        for (b in 0 until VW_BANDS) {
            val n = vwLineN[b]
            if (n == 0) continue
            val k = 1f - (b + 0.5f) / VW_BANDS
            val a = (VW_LINE_ALPHA * k * sqrt(k)).toInt().coerceIn(0, 255)
            if (a < 3) continue
            vwLinePaint.color = Color.argb(a, 128, 128, 136)
            canvas.drawLines(vwLines[b], 0, n, vwLinePaint)
        }
        canvas.restore()
    }

    @Suppress("DEPRECATION")
    private fun clipOut(canvas: Canvas, r: RectF) {
        if (Build.VERSION.SDK_INT >= 26) canvas.clipOutRect(r) else canvas.clipRect(r, Region.Op.DIFFERENCE)
    }

    /** Monta a mão 3D a partir do texto em HAND_MODEL (uma vez só). */
    private fun loadVirtualHand() {
        if (vhLoaded) return
        vhLoaded = true
        try {
            val bytes = Base64.decode(HAND_MODEL, Base64.DEFAULT)
            val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val nv = bb.short.toInt() and 0xFFFF
            val nt = bb.short.toInt() and 0xFFFF
            for (k in 0 until 63) vhRest[k] = bb.short / 100f
            val pos = FloatArray(nv * 3)
            val b1 = IntArray(nv)
            val b2 = IntArray(nv)
            val w = FloatArray(nv)
            for (v in 0 until nv) {
                pos[v * 3] = bb.short / 100f
                pos[v * 3 + 1] = bb.short / 100f
                pos[v * 3 + 2] = bb.short / 100f
                b1[v] = (bb.get().toInt() and 0xFF).coerceIn(0, VH_BONES - 1)
                b2[v] = (bb.get().toInt() and 0xFF).coerceIn(0, VH_BONES - 1)
                w[v] = (bb.get().toInt() and 0xFF) / 255f
            }
            val tri = IntArray(nt * 3)
            for (k in 0 until nt * 3) tri[k] = (bb.short.toInt() and 0xFFFF).coerceIn(0, nv - 1)
            // Arestas (para desenhar o contorno claro da mão).
            val map = HashMap<Long, Int>()
            val ev = IntArray(nt * 6)
            val et = IntArray(nt * 6)
            val ek = IntArray(nt * 6)
            var ne = 0
            for (t in 0 until nt) {
                for (e in 0..2) {
                    val a = tri[t * 3 + e]
                    val b = tri[t * 3 + (e + 1) % 3]
                    val lo = min(a, b)
                    val hi = max(a, b)
                    val key = lo.toLong() * 65536L + hi
                    val found = map[key]
                    if (found == null) {
                        map[key] = ne
                        ev[ne * 2] = lo
                        ev[ne * 2 + 1] = hi
                        et[ne * 2] = t
                        ek[ne * 2] = e
                        et[ne * 2 + 1] = -1
                        ne++
                    } else if (et[found * 2 + 1] < 0) {
                        et[found * 2 + 1] = t
                        ek[found * 2 + 1] = e
                    }
                }
            }
            // Palma no descanso: pulso -> nó do indicador, pulso -> nó do mindinho e a normal da palma.
            val r = vhRest
            val e1x = r[15] - r[0]
            val e1y = r[16] - r[1]
            val e1z = r[17] - r[2]
            val e2x = r[51] - r[0]
            val e2y = r[52] - r[1]
            val e2z = r[53] - r[2]
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            val l1 = sqrt(e1x * e1x + e1y * e1y + e1z * e1z)
            nx = nx / nl * l1
            ny = ny / nl * l1
            nz = nz / nl * l1
            vhT9[0] = e1x; vhT9[1] = e2x; vhT9[2] = nx
            vhT9[3] = e1y; vhT9[4] = e2y; vhT9[5] = ny
            vhT9[6] = e1z; vhT9[7] = e2z; vhT9[8] = nz
            if (!invert3(vhT9, vhErInv)) return
            for (b in 0 until VH_BONES) {
                val a = VH_BONE_A[b]
                vhBoneO[b * 3] = r[a * 3]
                vhBoneO[b * 3 + 1] = r[a * 3 + 1]
                vhBoneO[b * 3 + 2] = r[a * 3 + 2]
            }
            vhPos = pos
            vhB1 = b1
            vhB2 = b2
            vhW = w
            vhTri = tri
            vhEdgeV = ev
            vhEdgeT = et
            vhEdgeK = ek
            vhEdgeN = ne
            vhOut = Array(VH_HANDS) { FloatArray(nv * 3) }
            vhVis = Array(VH_HANDS) { BooleanArray(nt) }
            vhCol = Array(VH_HANDS) { IntArray(nt) }
            vhOrd = Array(VH_HANDS) { IntArray(nt) }
            vhDepth = FloatArray(nt)
            vhPaths = Array(VH_HANDS) { Array(nt) { Path() } }
            vhRim = Array(VH_HANDS) { IntArray(nt) }
            vhNV = nv
            vhNT = nt
        } catch (e: Exception) {
            vhNV = 0
            vhNT = 0
        }
    }

    /** out = inversa da matriz 3x3 m (em linha). false se não tem inversa. */
    private fun invert3(m: FloatArray, out: FloatArray): Boolean {
        val c0 = m[4] * m[8] - m[5] * m[7]
        val c1 = m[5] * m[6] - m[3] * m[8]
        val c2 = m[3] * m[7] - m[4] * m[6]
        val det = m[0] * c0 + m[1] * c1 + m[2] * c2
        if (abs(det) < 1e-9f) return false
        val id = 1f / det
        out[0] = c0 * id
        out[1] = (m[2] * m[7] - m[1] * m[8]) * id
        out[2] = (m[1] * m[5] - m[2] * m[4]) * id
        out[3] = c1 * id
        out[4] = (m[0] * m[8] - m[2] * m[6]) * id
        out[5] = (m[2] * m[3] - m[0] * m[5]) * id
        out[6] = c2 * id
        out[7] = (m[1] * m[6] - m[0] * m[7]) * id
        out[8] = (m[0] * m[4] - m[1] * m[3]) * id
        return true
    }

    /** Prepara as mãos 3D deste quadro (uma vez só; os dois olhos desenham as mesmas). */
    private fun prepareVirtualHands(iw: Float, ih: Float) {
        vhCount = 0
        loadVirtualHand()
        if (vhNT == 0) return
        val res = result ?: return
        val hands = res.landmarks()
        val hd = try {
            res.handedness()
        } catch (e: Exception) {
            null
        }
        var slot = 0
        for ((idx, hand) in hands.withIndex()) {
            if (slot >= VH_HANDS) break
            if (hand.size < 21) continue
            for (k in 0 until 21) {
                vhJ[k * 3] = hand[k].x() * iw
                vhJ[k * 3 + 1] = hand[k].y() * ih
                vhJ[k * 3 + 2] = hand[k].z() * iw
            }
            var label = ""
            if (hd != null && idx < hd.size && hd[idx].isNotEmpty()) label = hd[idx][0].categoryName() ?: ""
            // O modelo é uma mão direita. O MediaPipe chama de "Left" a mão que, na imagem, tem o formato de uma mão
            // direita (ele imagina a imagem espelhada). A outra mão é o modelo espelhado.
            val hsign = (if (label.equals("Left", ignoreCase = true)) 1f else -1f) * VH_HAND_FLIP
            if (buildVirtualHand(slot, hsign)) {
                vhHandIdx[slot] = idx
                slot++
            }
        }
        vhCount = slot
    }

    /**
     * Leva a mão do modelo até a sua: a palma acompanha o pulso e os nós do indicador e do mindinho, e cada pedaço de
     * dedo acompanha a junta onde começa e para onde aponta. hsign = -1 espelha o modelo (a outra mão).
     */
    private fun buildVirtualHand(h: Int, hsign: Float): Boolean {
        val r = vhRest
        val j = vhJ
        // Normal da palma no descanso e agora.
        val nr = FloatArray(3)
        val nc = FloatArray(3)
        if (!palmNormal(r, nr) || !palmNormal(j, nc)) return false
        val sRest = dist3(r, 0, 5) + dist3(r, 0, 9) + dist3(r, 0, 17)
        val sCur = dist3(j, 0, 5) + dist3(j, 0, 9) + dist3(j, 0, 17)
        if (sRest < 1e-4f || sCur < 4f) return false
        val s = sCur / sRest

        // Osso 0: a palma inteira (pulso e costas da mão).
        val l1 = dist3(r, 0, 5) * s
        val ex1 = j[15] - j[0]
        val ey1 = j[16] - j[1]
        val ez1 = j[17] - j[2]
        val ex2 = j[51] - j[0]
        val ey2 = j[52] - j[1]
        val ez2 = j[53] - j[2]
        val ex3 = nc[0] * hsign * l1
        val ey3 = nc[1] * hsign * l1
        val ez3 = nc[2] * hsign * l1
        val iv = vhErInv
        for (c in 0..2) {
            vhBoneM[c] = ex1 * iv[c] + ex2 * iv[3 + c] + ex3 * iv[6 + c]
            vhBoneM[3 + c] = ey1 * iv[c] + ey2 * iv[3 + c] + ey3 * iv[6 + c]
            vhBoneM[6 + c] = ez1 * iv[c] + ez2 * iv[3 + c] + ez3 * iv[6 + c]
        }
        vhBoneC[0] = j[0]
        vhBoneC[1] = j[1]
        vhBoneC[2] = j[2]

        // Ossos 1 a 15: os pedaços dos dedos.
        val xr = FloatArray(3)
        val yr = FloatArray(3)
        val zr = FloatArray(3)
        val xc = FloatArray(3)
        val yc = FloatArray(3)
        val zc = FloatArray(3)
        for (b in 1 until VH_BONES) {
            val a = VH_BONE_A[b]
            val e = VH_BONE_C[b]
            val lr = boneFrame(r, a, e, nr, xr, yr, zr)
            val lc = boneFrame(j, a, e, nc, xc, yc, zc)
            if (lr < 1e-4f || lc < 1e-4f) return false
            // A base do polegar (osso 1) pode esticar mais, para não abrir buraco quando o polegar se afasta.
            val sl = if (b == 1) (lc / lr).coerceIn(0.4f * s, 2.4f * s) else (lc / lr).coerceIn(0.6f * s, 1.6f * s)
            val sy = hsign * s
            val o = b * 9
            for (row in 0..2) {
                for (col in 0..2) {
                    vhBoneM[o + row * 3 + col] = xc[row] * sl * xr[col] + yc[row] * sy * yr[col] + zc[row] * s * zr[col]
                }
            }
            vhBoneC[b * 3] = j[a * 3]
            vhBoneC[b * 3 + 1] = j[a * 3 + 1]
            vhBoneC[b * 3 + 2] = j[a * 3 + 2]
        }

        // Vértices: cada um segue o seu osso (e, perto das juntas, um pouco do osso vizinho).
        val out = vhOut[h]
        val pos = vhPos
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (v in 0 until vhNV) {
            val px = pos[v * 3]
            val py = pos[v * 3 + 1]
            val pz = pos[v * 3 + 2]
            val w1 = vhW[v]
            var qx = 0f
            var qy = 0f
            var qz = 0f
            for (pass in 0..1) {
                val b = if (pass == 0) vhB1[v] else vhB2[v]
                val w = if (pass == 0) w1 else 1f - w1
                if (w <= 0f) continue
                val dx = px - vhBoneO[b * 3]
                val dy = py - vhBoneO[b * 3 + 1]
                val dz = pz - vhBoneO[b * 3 + 2]
                val m = b * 9
                qx += w * (vhBoneC[b * 3] + vhBoneM[m] * dx + vhBoneM[m + 1] * dy + vhBoneM[m + 2] * dz)
                qy += w * (vhBoneC[b * 3 + 1] + vhBoneM[m + 3] * dx + vhBoneM[m + 4] * dy + vhBoneM[m + 5] * dz)
                qz += w * (vhBoneC[b * 3 + 2] + vhBoneM[m + 6] * dx + vhBoneM[m + 7] * dy + vhBoneM[m + 8] * dz)
            }
            out[v * 3] = qx
            out[v * 3 + 1] = qy
            out[v * 3 + 2] = qz
            if (qx < minX) minX = qx
            if (qx > maxX) maxX = qx
            if (qy < minY) minY = qy
            if (qy > maxY) maxY = qy
        }
        vhBox[h][0] = minX
        vhBox[h][1] = minY
        vhBox[h][2] = maxX
        vhBox[h][3] = maxY

        // Triângulos virados para você: cor (escuro no meio, claro na beirada, como a mão do Meta Quest) e distância.
        val tri = vhTri
        val vis = vhVis[h]
        val col = vhCol[h]
        val ord = vhOrd[h]
        val paths = vhPaths[h]
        val lx = 0.25f
        val ly = -0.55f
        val lz = -0.8f
        val ll = sqrt(lx * lx + ly * ly + lz * lz)
        var n = 0
        for (t in 0 until vhNT) {
            val ia = tri[t * 3] * 3
            val ib = tri[t * 3 + 1] * 3
            val ic = tri[t * 3 + 2] * 3
            val ux = out[ib] - out[ia]
            val uy = out[ib + 1] - out[ia + 1]
            val uz = out[ib + 2] - out[ia + 2]
            val wx = out[ic] - out[ia]
            val wy = out[ic + 1] - out[ia + 1]
            val wz = out[ic + 2] - out[ia + 2]
            val nx = (uy * wz - uz * wy) * hsign
            val ny = (uz * wx - ux * wz) * hsign
            val nz = (ux * wy - uy * wx) * hsign
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            vis[t] = len > 1e-6f && nz < 0f
            if (!vis[t]) continue
            val edge = 1f - abs(nz) / len
            var kk = ((edge - 0.55f) / 0.4f).coerceIn(0f, 1f)
            kk = kk * kk * (3f - 2f * kk)
            val light = 0.85f + 0.25f * max(0f, (nx * lx + ny * ly + nz * lz) / (len * ll))
            val cr = 52f * light * (1f - kk) + 240f * kk
            val cg = 56f * light * (1f - kk) + 244f * kk
            val cb = 64f * light * (1f - kk) + 252f * kk
            col[t] = Color.rgb(min(255, cr.toInt()), min(255, cg.toInt()), min(255, cb.toInt()))
            vhDepth[t] = out[ia + 2] + out[ib + 2] + out[ic + 2]
            val p = paths[t]
            p.reset()
            p.moveTo(out[ia], out[ia + 1])
            p.lineTo(out[ib], out[ib + 1])
            p.lineTo(out[ic], out[ic + 1])
            p.close()
            ord[n++] = t
        }
        // De trás (z grande) para a frente.
        for (a in 1 until n) {
            val v = ord[a]
            var b = a - 1
            while (b >= 0 && vhDepth[ord[b]] < vhDepth[v]) {
                ord[b + 1] = ord[b]
                b--
            }
            ord[b + 1] = v
        }
        vhOrdN[h] = n

        // Contorno: arestas entre um triângulo que você vê e um que não vê (ou na borda do modelo).
        // Guarda no triângulo visível, para o contorno escondido atrás de um dedo ficar coberto por ele.
        val rim = vhRim[h]
        rim.fill(0)
        for (e in 0 until vhEdgeN) {
            val t1 = vhEdgeT[e * 2]
            val t2 = vhEdgeT[e * 2 + 1]
            val v1 = vis[t1]
            val v2 = t2 >= 0 && vis[t2]
            if (v1 == v2) continue
            val side = if (v1) 0 else 1
            val t = vhEdgeT[e * 2 + side]
            rim[t] = rim[t] or (1 shl vhEdgeK[e * 2 + side])
        }
        vhTipX[h] = j[INDEX_TIP * 3]
        vhTipY[h] = j[INDEX_TIP * 3 + 1]
        vhTipR[h] = hypot(j[27] - j[0], j[28] - j[1]) * 0.045f
        return true
    }

    /** Normal da palma (pulso, nó do indicador e nó do mindinho), tamanho 1. */
    private fun palmNormal(p: FloatArray, out: FloatArray): Boolean {
        val ax = p[15] - p[0]
        val ay = p[16] - p[1]
        val az = p[17] - p[2]
        val bx = p[51] - p[0]
        val by = p[52] - p[1]
        val bz = p[53] - p[2]
        val nx = ay * bz - az * by
        val ny = az * bx - ax * bz
        val nz = ax * by - ay * bx
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 1e-6f) return false
        out[0] = nx / l
        out[1] = ny / l
        out[2] = nz / l
        return true
    }

    private fun dist3(p: FloatArray, a: Int, b: Int): Float {
        val dx = p[b * 3] - p[a * 3]
        val dy = p[b * 3 + 1] - p[a * 3 + 1]
        val dz = p[b * 3 + 2] - p[a * 3 + 2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /**
     * Eixos de um pedaço de dedo (da junta a até a junta e): x = para onde o dedo aponta, y = a normal da palma
     * (deixada em ângulo reto com x) e z = o terceiro. Devolve o comprimento do pedaço.
     */
    private fun boneFrame(p: FloatArray, a: Int, e: Int, n: FloatArray, x: FloatArray, y: FloatArray, z: FloatArray): Float {
        x[0] = p[e * 3] - p[a * 3]
        x[1] = p[e * 3 + 1] - p[a * 3 + 1]
        x[2] = p[e * 3 + 2] - p[a * 3 + 2]
        val l = sqrt(x[0] * x[0] + x[1] * x[1] + x[2] * x[2])
        if (l < 1e-6f) return 0f
        x[0] /= l
        x[1] /= l
        x[2] /= l
        val d = n[0] * x[0] + n[1] * x[1] + n[2] * x[2]
        y[0] = n[0] - x[0] * d
        y[1] = n[1] - x[1] * d
        y[2] = n[2] - x[2] * d
        var yl = sqrt(y[0] * y[0] + y[1] * y[1] + y[2] * y[2])
        if (yl < 1e-4f) {
            // O dedo aponta na direção da normal da palma: usa qualquer direção em ângulo reto.
            y[0] = -x[1]
            y[1] = x[0]
            y[2] = 0f
            yl = sqrt(y[0] * y[0] + y[1] * y[1])
            if (yl < 1e-4f) {
                y[0] = 1f
                y[1] = 0f
                yl = 1f
            }
        }
        y[0] /= yl
        y[1] /= yl
        y[2] /= yl
        z[0] = x[1] * y[2] - x[2] * y[1]
        z[1] = x[2] * y[0] - x[0] * y[2]
        z[2] = x[0] * y[1] - x[1] * y[0]
        return l
    }

    /** Desenha a mão 3D h (preparada em pixels da imagem) numa região da tela. */
    private fun drawVirtualHand(canvas: Canvas, h: Int, scale: Float, ox: Float, oy: Float) {
        val n = vhOrdN[h]
        if (n == 0) return
        val bx = vhBox[h]
        val pad = 8f
        canvas.saveLayerAlpha(
            ox + bx[0] * scale - pad, oy + bx[1] * scale - pad, ox + bx[2] * scale + pad, oy + bx[3] * scale + pad,
            VH_ALPHA
        )
        canvas.translate(ox, oy)
        canvas.scale(scale, scale)
        val ord = vhOrd[h]
        val col = vhCol[h]
        val paths = vhPaths[h]
        val rim = vhRim[h]
        val tri = vhTri
        val out = vhOut[h]
        vhRimPaint.strokeWidth = VH_RIM_W / scale
        // De trás para a frente: cada triângulo e, logo em seguida, o contorno dele.
        for (i in 0 until n) {
            val t = ord[i]
            vhFillPaint.color = col[t]
            canvas.drawPath(paths[t], vhFillPaint)
            val mask = rim[t]
            if (mask == 0) continue
            for (e in 0..2) {
                if (mask and (1 shl e) == 0) continue
                val a = tri[t * 3 + e] * 3
                val b = tri[t * 3 + (e + 1) % 3] * 3
                canvas.drawLine(out[a], out[a + 1], out[b], out[b + 1], vhRimPaint)
            }
        }
        canvas.restore()
        // Pontinho branco na ponta do indicador (é ele que encosta nos ícones).
        fillPaint.color = Color.argb(230, 255, 255, 255)
        canvas.drawCircle(ox + vhTipX[h] * scale, oy + vhTipY[h] * scale, max(vhTipR[h] * scale, 3f), fillPaint)
    }

    /** Desenho dos cartões da aba "Mundo": uma câmera (mundo real) ou o chão quadriculado (mundo virtual). */
    private fun drawWorldCard(canvas: Canvas, o: Int, cx: Float, cy: Float, sz: Float) {
        if (o == 0) {
            fillPaint.color = Color.argb(235, 255, 255, 255)
            rect.set(cx - sz * 0.45f, cy - sz * 0.88f, cx + sz * 0.15f, cy - sz * 0.45f)
            canvas.drawRoundRect(rect, sz * 0.12f, sz * 0.12f, fillPaint)
            rect.set(cx - sz * 1.1f, cy - sz * 0.62f, cx + sz * 1.1f, cy + sz * 0.72f)
            canvas.drawRoundRect(rect, sz * 0.25f, sz * 0.25f, fillPaint)
            fillPaint.color = Color.rgb(60, 70, 90)
            canvas.drawCircle(cx, cy + sz * 0.05f, sz * 0.44f, fillPaint)
            fillPaint.color = Color.rgb(120, 170, 230)
            canvas.drawCircle(cx, cy + sz * 0.05f, sz * 0.27f, fillPaint)
        } else {
            val w = sz * 1.3f
            val top = cy - sz * 0.9f
            val bot = cy + sz * 0.8f
            rect.set(cx - w, top, cx + w, bot)
            fillPaint.color = Color.rgb(6, 6, 8)
            canvas.drawRoundRect(rect, sz * 0.2f, sz * 0.2f, fillPaint)
            canvas.save()
            canvas.clipRect(rect)
            val hor = top + (bot - top) * 0.38f
            vwLinePaint.strokeWidth = max(1f, sz * 0.045f)
            for (k in 1..5) {
                val t = k / 5f
                val y = hor + (bot - hor) * t * t
                vwLinePaint.color = Color.argb((60 + 150 * t).toInt(), 140, 140, 150)
                canvas.drawLine(cx - w, y, cx + w, y, vwLinePaint)
            }
            vwLinePaint.color = Color.argb(170, 140, 140, 150)
            for (k in -4..4) canvas.drawLine(cx + k * w * 0.07f, hor, cx + k * w * 0.55f, bot, vwLinePaint)
            canvas.restore()
            canvas.drawRoundRect(rect, sz * 0.2f, sz * 0.2f, glassRingPaint)
        }
    }

    // ---------- desenhos dos ícones (tudo feito com formas simples, em branco) ----------

    private fun glyphGear(canvas: Canvas, cx: Float, cy: Float, r: Float, hole: Int) {
        val outer = r * 0.54f
        val inner = outer * 0.76f
        glyphPath.reset()
        for (k in 0 until 8) {
            val a = k * (TWO_PI_F / 8f)
            val a0 = a - 0.30f
            val a1 = a - 0.16f
            val a2 = a + 0.16f
            val a3 = a + 0.30f
            if (k == 0) glyphPath.moveTo(cx + inner * cos(a0), cy + inner * sin(a0)) else glyphPath.lineTo(cx + inner * cos(a0), cy + inner * sin(a0))
            glyphPath.lineTo(cx + outer * cos(a1), cy + outer * sin(a1))
            glyphPath.lineTo(cx + outer * cos(a2), cy + outer * sin(a2))
            glyphPath.lineTo(cx + inner * cos(a3), cy + inner * sin(a3))
        }
        glyphPath.close()
        fillPaint.color = Color.WHITE
        canvas.drawPath(glyphPath, fillPaint)
        fillPaint.color = hole
        canvas.drawCircle(cx, cy, outer * 0.36f, fillPaint)
    }

    private fun glyphPlay(canvas: Canvas, cx: Float, cy: Float, r: Float, hole: Int) {
        val w = r * 0.58f
        val h = w * 0.72f
        rect.set(cx - w, cy - h, cx + w, cy + h)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(rect, w * 0.38f, w * 0.38f, fillPaint)
        glyphPath.reset()
        glyphPath.moveTo(cx - w * 0.22f, cy - h * 0.52f)
        glyphPath.lineTo(cx - w * 0.22f, cy + h * 0.52f)
        glyphPath.lineTo(cx + w * 0.44f, cy)
        glyphPath.close()
        fillPaint.color = hole
        canvas.drawPath(glyphPath, fillPaint)
    }

    /** Logo do Chrome: roda vermelha, verde e amarela com o miolo azul. */
    private fun glyphChrome(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val rad = r * 0.62f
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        fillPaint.color = Color.rgb(234, 67, 53)      // vermelho (em cima)
        canvas.drawArc(rect, 210f, 120f, true, fillPaint)
        fillPaint.color = Color.rgb(52, 168, 83)      // verde (embaixo à esquerda)
        canvas.drawArc(rect, 90f, 120f, true, fillPaint)
        fillPaint.color = Color.rgb(251, 188, 5)      // amarelo (embaixo à direita)
        canvas.drawArc(rect, 330f, 120f, true, fillPaint)
        fillPaint.color = Color.WHITE
        canvas.drawCircle(cx, cy, rad * 0.52f, fillPaint)
        fillPaint.color = Color.rgb(66, 133, 244)
        canvas.drawCircle(cx, cy, rad * 0.40f, fillPaint)
    }

    private fun glyphGrid(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val sq = r * 0.30f
        val g = r * 0.07f
        fillPaint.color = Color.WHITE
        for (a in 0..1) {
            for (b in 0..1) {
                val x = cx + (if (a == 0) -g - sq else g)
                val y = cy + (if (b == 0) -g - sq else g)
                rect.set(x, y, x + sq, y + sq)
                canvas.drawRoundRect(rect, sq * 0.28f, sq * 0.28f, fillPaint)
            }
        }
    }

    private fun glyphCube(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val c = r * 0.52f
        val dx = c * 0.866f
        // Topo.
        glyphPath.reset()
        glyphPath.moveTo(cx, cy - c)
        glyphPath.lineTo(cx + dx, cy - c * 0.5f)
        glyphPath.lineTo(cx, cy)
        glyphPath.lineTo(cx - dx, cy - c * 0.5f)
        glyphPath.close()
        fillPaint.color = Color.WHITE
        canvas.drawPath(glyphPath, fillPaint)
        // Lado esquerdo.
        glyphPath.reset()
        glyphPath.moveTo(cx - dx, cy - c * 0.5f)
        glyphPath.lineTo(cx, cy)
        glyphPath.lineTo(cx, cy + c)
        glyphPath.lineTo(cx - dx, cy + c * 0.5f)
        glyphPath.close()
        fillPaint.color = Color.argb(215, 255, 255, 255)
        canvas.drawPath(glyphPath, fillPaint)
        // Lado direito.
        glyphPath.reset()
        glyphPath.moveTo(cx, cy)
        glyphPath.lineTo(cx + dx, cy - c * 0.5f)
        glyphPath.lineTo(cx + dx, cy + c * 0.5f)
        glyphPath.lineTo(cx, cy + c)
        glyphPath.close()
        fillPaint.color = Color.argb(160, 255, 255, 255)
        canvas.drawPath(glyphPath, fillPaint)
    }

    private val appNames = arrayOf("Ajustes", "YouTube", "Jogos", "Chrome")

    /** Ícone de vidro: botão colorido com brilho, anel claro e um desenho branco (e o nome, na janela). */
    private fun drawIcon(canvas: Canvas, i: Int) {
        val iconS = barIconS      // no formato "Pulso" os ícones são menores
        val gap = barGap
        val grid = menuLayout == LAYOUT_GRID
        val state = iconState[i]
        val half = iconS / 2f * iconScale[i]
        val cx = iconCX[i]
        val cy = iconCY[i]
        val rr = half * 0.56f

        // Brilho em volta quando o dedo encosta ou segura.
        if (iconGlow[i] > 0.01f) {
            fillPaint.color = Color.argb((80f * iconGlow[i]).toInt(), 255, 255, 255)
            if (grid) {
                rect.set(cx - half * 1.22f, cy - half * 1.22f, cx + half * 1.22f, cy + half * 1.22f)
                canvas.drawRoundRect(rect, rr * 1.3f, rr * 1.3f, fillPaint)
            } else {
                canvas.drawCircle(cx, cy, half * 1.30f, fillPaint)
            }
        }
        // Botão.
        fillPaint.color = withAlpha(iconColors[i], 205)
        if (grid) {
            rect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawRoundRect(rect, rr, rr, fillPaint)
            rect.set(cx - half * 0.86f, cy - half * 0.96f, cx + half * 0.86f, cy - half * 0.05f)
            fillPaint.color = Color.argb(46, 255, 255, 255)
            canvas.drawRoundRect(rect, rr * 0.8f, rr * 0.8f, fillPaint)    // reflexo de cima
            rect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawRoundRect(rect, rr, rr, glassRingPaint)
        } else {
            canvas.drawCircle(cx, cy, half, fillPaint)
            fillPaint.color = Color.argb(48, 255, 255, 255)
            canvas.drawCircle(cx, cy - half * 0.26f, half * 0.74f, fillPaint)   // reflexo de cima
            canvas.drawCircle(cx, cy, half, glassRingPaint)
        }

        // Desenho.
        val hole = shade(iconColors[i], 0.78f)
        when (i) {
            SETTINGS_ICON -> glyphGear(canvas, cx, cy, half, hole)
            YOUTUBE_ICON -> glyphPlay(canvas, cx, cy, half, hole)
            GAME_ICON -> glyphCube(canvas, cx, cy, half)
            GAMES_ICON -> glyphPad(canvas, cx, cy, half, hole)
            CHROME_ICON -> glyphChrome(canvas, cx, cy, half)
            else -> glyphGrid(canvas, cx, cy, half)
        }

        if (state == 2) {
            if (grid) {
                rect.set(cx - half * 1.05f, cy - half * 1.05f, cx + half * 1.05f, cy + half * 1.05f)
                canvas.drawRoundRect(rect, rr * 1.1f, rr * 1.1f, pressRingPaint)
            } else {
                canvas.drawCircle(cx, cy, half * 1.06f, pressRingPaint)
            }
        }

        if (grid) {
            // Nome do app embaixo do ícone; um anel claro marca o app que está aberto.
            thinPaint.textAlign = Paint.Align.CENTER
            thinPaint.textSize = iconS * 0.21f
            canvas.drawText(appNames[i], cx, cy + iconS / 2f + iconS * 0.27f, thinPaint)
            if (iconDot[i] > 0.02f) {
                glassRingPaint.color = Color.argb((235f * iconDot[i]).toInt(), 255, 255, 255)
                rect.set(cx - iconS * 0.56f, cy - iconS * 0.56f, cx + iconS * 0.56f, cy + iconS * 0.56f)
                canvas.drawRoundRect(rect, rr * 1.15f, rr * 1.15f, glassRingPaint)
                glassRingPaint.color = Color.argb(140, 255, 255, 255)
            }
        } else if (iconDot[i] > 0.02f) {
            // Bolinha branca embaixo do ícone que está com o menu aberto.
            fillPaint.color = Color.WHITE
            canvas.drawCircle(cx, cy + iconS / 2f + gap * 0.45f, gap * 0.28f * iconDot[i], fillPaint)
        }
    }

    private companion object {
        // Pontos da mão no modelo do MediaPipe.
        const val WRIST = 0
        const val THUMB_TIP = 4
        const val INDEX_TIP = 8
        const val MIDDLE_MCP = 9

        // Sensibilidade da pinça (distância polegar-indicador / tamanho da mão).
        // Quanto MAIOR o número, mais "fácil" é pegar/soltar.
        const val PINCH_START = 0.30f
        const val PINCH_RELEASE = 0.45f

        const val TAP_MAX_MS = 900L     // pinça mais curta que isso (sem a mão se afastar) = toque
        const val DRAG_START = 0.4f     // quanto a mão pode se afastar (em tamanhos de ícone) e ainda ser toque

        const val TAN_HALF_FOV = 0.6494f   // tan(33 graus): câmera com ~66 graus no lado maior da imagem
        const val OFFSCREEN = 100000f      // "bem longe da tela"

        // Profundidade do menu (afastar/aproximar com a pinça na barrinha).
        const val DEPTH_MIN_Z = 0.6f       // mais perto (menu ~1,7x maior)
        const val DEPTH_MAX_Z = 2.2f       // mais longe (menu ~0,45x)
        const val DEPTH_GAIN = 1.5f        // sensibilidade ao empurrar/puxar a mão (maior = muda mais rápido)
        const val DEPTH_DEAD = 0.05f       // zona morta: pequenas variações do tamanho da mão não contam
        const val DEPTH_HAND_SMOOTH = 0.3f // suaviza o tamanho da mão (tremida do hand tracking)
        const val DEPTH_EASE = 0.4f        // o menu anda suave até a nova distância
        const val DEPTH_PARALLAX = 0.02f   // efeito 3D no VR Box (fração da largura; 0 = desliga)
        const val WALK_MIN_Z = 0.4f        // andando para a frente, o menu chega até aqui (~2,5x maior)
        const val WALK_MAX_Z = 3.0f        // andando para trás, o menu vai até aqui (~0,33x)
        const val WALK_EASE = 0.25f        // o menu acompanha suave o quanto você andou
        const val DEPTH_LABEL_MS = 900L    // quanto tempo o texto "Distância" fica na tela

        const val ICON_COUNT = 9     // menus: 0 a 3 têm ícone; 4 (Tiro), 5 (Física), 6 (Robô), 7 (Blocos) e 8 (Humano) abrem pela lista de Jogos
        const val ICON_SHOWN = 4     // ícones que aparecem na barra (Ajustes, YouTube, Jogos e Chrome)
        const val CHROME_ICON = 3    // o 4º ícone abre o Chrome (navegador no Google)
        const val SITE_YOUTUBE = 0   // site que a janela da web mostra (para onWebSite)
        const val SITE_CHROME = 1
        const val YOUTUBE_ICON = 1   // o ícone vermelho abre o YouTube
        const val SETTINGS_ICON = 0  // o ícone verde abre as configurações
        const val GAMES_ICON = 2     // o ícone azul abre a lista de jogos
        const val SHOOT_MENU = 4     // jogo de tiro (teste)
        const val PHYS_MENU = 5      // jogo de física (teste)
        const val ROBOT_MENU = 6     // jogo do robô (teste)
        const val GUN_ON_FRAMES = 3  // quadros com a mão fechada para a pistola aparecer
        const val GUN_MAX_FACES = 400 // triângulos da pistola 3D
        // Pistola 9mm (PSX Firearms Free, heyheythere, CC BY 4.0): 244 triângulos. Formato: 2 bytes com a quantidade;
        // depois, para cada triângulo, 3 pontos (x = cano, y = cima, z = lado, em milésimos de bloco, 16 bits) e a cor (RGB).
        const val GUN_MODEL = "9ACiGwUNOwKiGwUNxf2iG/8Pxf02Nj2iGwUNOwKiG/8Pxf2iG/8POwIzMztE+wUNxf1E+wUNOwJE+/8POwI2Nj5E+wUNxf1E+/8POwJE+/8Pxf00NDtE+wUNOwKiGwUNOwKiG/8POwIyMjlE+wUNOwKiG/8POwJE+/8POwIwMDaiGwUNxf1E+wUNxf1E+/8Pxf0yMjmiGwUNxf1E+/8Pxf2iG/8Pxf01NTyiG/8POwKiG/8Pxf1E+/8Pxf0qKjCiG/8POwJE+/8Pxf1E+/8POwIqKjBE+wUNOwJE+wUNxf2iGwUNxf0vLzVE+wUNOwKiGwUNxf2iGwUNOwI0NDtKCAUNygJE+4IOygJE+wUNygI6OkJE+wUNNv1E+4IONv1KCAUNNv06OkJKCAUNygJE+wUNygKA/coKygIhISGA/coKNv1E+wUNNv1KCAUNNv0hISFKCAUNygKA/coKygK2+kj8ygI6OkK2+kj8Nv2A/coKNv1KCAUNNv06OkK2+kj8ygJ/BUj8ygJKCAUNygJjY2tKCAUNNv1/BUj8Nv22+kj8Nv1jY2tE+wUNygJE+4IOygJE+4IONv04OEBE+wUNygJE+4IONv1E+wUNNv05OUGA/coKygJE+wUNygJE+wUNNv03Nz+A/coKygJE+wUNNv2A/coKNv03Nz+2+kj8ygKA/coKygKA/coKNv04OD+2+kj8ygKA/coKNv22+kj8Nv05OUB/BUj8ygK2+kj8ygK2+kj8Nv0qKi9/BUj8ygK2+kj8Nv1/BUj8Nv0qKi9KCAUNygJ/BUj8ygJ/BUj8Nv03Nz9KCAUNygJ/BUj8Nv1KCAUNNv01NTxE+4IOygJKCAUNygJKCAUNNv0xMThE+4IOygJKCAUNNv1E+4IONv0xMTgNEkANAABnETUNpwDGEXEHpwAuLjUNEkANAADGEXEHpwBrElUHAAAzMzpnETUNpwDBECoNAAAiEY0HAAAtLTRnETUNpwAiEY0HAADGEXEHpwAxMTjBECoNAABnETUNWf/GEXEHWf8uLjTBECoNAADGEXEHWf8iEY0HAAAxMThnETUNWf8NEkANAABrElUHAAAuLjVnETUNWf9rElUHAADGEXEHWf8zMzprElUHAADGEXEHpwBAEPIEAAA5OUFrElUHAABAEPIEAAAaEJUFWf85OUHGEXEHpwAiEY0HAABAEPIEAAA3Nz8iEY0HAAAaEJUFpwBAEPIEAAA3Nz8iEY0HAADGEXEHWf/0DzcGAAAyMjkiEY0HAAD0DzcGAAAaEJUFpwAxMTjGEXEHWf9rElUHAAD0DzcGAAA4OD9rElUHAAAaEJUFWf/0DzcGAAA4OD8aEJUFWf9AEPIEAAD7CL8EAAA3Nz8aEJUFWf/7CL8EAAAICWUFWf83Nz5AEPIEAAAaEJUFpwAICWUFpwA4OD9AEPIEAAAICWUFpwD7CL8EAAA3Nz4aEJUFpwD0DzcGAAAWCQsGAAAzMzoaEJUFpwAWCQsGAAAICWUFpwAzMzr0DzcGAAAaEJUFWf8ICWUFWf80NDz0DzcGAAAICWUFWf8WCQsGAAAzMzoICWUFWf/7CL8EAAC3BrsFAAAwMDcICWUFWf+3BrsFAAD8BlMGWf8tLTP7CL8EAAAICWUFpwD8BlMGpwAwMDf7CL8EAAD8BlMGpwC3BrsFAAAtLTMICWUFpwAWCQsGAABBB+sGAAAyMjkICWUFpwBBB+sGAAD8BlMGpwAvLzYWCQsGAAAICWUFWf/8BlMGWf8wMDcWCQsGAAD8BlMGWf9BB+sGAAAvLzVnETUNWf/BECoNAABnETUNpwAqKi9nETUNWf9nETUNpwANEkANAAAqKi/8BlMGWf+3BrsFAAD8BlMGpwAqKi/8BlMGWf/8BlMGpwBBB+sGAAAqKi8n+r4QvgDl+r4QvgDl+rgTvgAqLzvl+rgTQv/l+r4QQv8n+r4QQv8qLzsn+r4QvgDl+rgTvgCY+dUUvgAtM0CY+dUUQv/l+rgTQv8n+r4QQv8tM0CY+dUUvgCq+BcUvgDH+dsRvgA0PErH+dsRQv+q+BcUQv+Y+dUUQv80PEqY+dUUvgDH+dsRvgAn+r4QvgAyOUcn+r4QQv/H+dsRQv+Y+dUUQv8yOUfl+rgTvgDl+r4QvgDl+r4QQv8qMDzl+rgTvgDl+r4QQv/l+rgTQv8qMDyY+dUUvgDl+rgTvgDl+rgTQv8sMj+Y+dUUvgDl+rgTQv+Y+dUUQv8uNUGq+BcUvgCY+dUUvgCY+dUUQv85QVGq+BcUvgCY+dUUQv+q+BcUQv85QVHH+dsRvgCq+BcUvgCq+BcUQv86QlLH+dsRvgCq+BcUQv/H+dsRQv86QlIn+r4QvgDH+dsRvgDH+dsRQv86QlIn+r4QvgDH+dsRQv8n+r4QQv86QlLl+r4QvgAn+r4QvgAn+r4QQv8qLzvl+r4QvgAn+r4QQv/l+r4QQv8qLzti/Kf8DAIyBKf8DAKdBqYMDAIqLzti/Kf8DAKdBqYMDAL9/qYMDAIqLzv9/qYM9P2dBqYM9P0yBKf89P0qLzv9/qYM9P0yBKf89P1i/Kf89P0qLzsyBKf8DAJi/Kf8DAJi/Kf89P0qLzsyBKf8DAJi/Kf89P0yBKf89P0qLzudBqYMDAIyBKf8DAIyBKf89P0qLzudBqYMDAIyBKf89P2dBqYM9P0qLzv9/qYMDAKdBqYMDAKdBqYM9P0qLzv9/qYMDAKdBqYM9P39/qYM9P0qLzti/Kf8DAL9/qYMDAL9/qYM9P0qLzti/Kf8DAL9/qYM9P1i/Kf89P0qLzsaAKYMKv8aAD4NaP/TAz4NaP93ZSoaAKYMKv/TAz4NaP/TA6YMKv+DWS8aAD4NaP8aAHwNAADTA3wNAAB3ZSoaAD4NaP/TA3wNAADTAz4NaP+DWS8aAHwNAAAaAD4NmADTAz4NmAB3XyoaAHwNAADTAz4NmADTA3wNAACDWS8aAD4NmAAaAKYM1gDTA6YM1gB3ZSoaAD4NmADTA6YM1gDTAz4NmACDWS8aAKYM1gAaAA8MmADTAw8MmAB4ZioaAKYM1gDTAw8MmADTA6YM1gB+VDAaAA8MmAAaANALAADTA9ALAAB4ZioaAA8MmADTA9ALAADTAw8MmACEWjAaANALAAAaAA8MaP/TAw8MaP95ZyoaANALAADTAw8MaP/TA9ALAACFWjAaAA8MaP8aAKYMKv/TA6YMKv94ZioaAA8MaP/TA6YMKv/TAw8MaP+EWTDTAw8MaP/TA6YMKv/TAz4NaP99TTvTAz4NaP/TA3wNAADTAz4NmABfNSPTAz4NmADTA6YM1gDTAw8MmAB9TTvTAw8MmADTA9ALAADTAw8MaP9fNSrTAw8MaP/TAz4NaP/TAz4NmABlOy/TAz4NmADTAw8MmADTAw8MaP9xQS8aAKYMKv8aAA8MaP8aANALAACDWS8aANALAAAaAA8MmAAaAKYM1gCDWS8aAKYM1gAaAD4NmAAaAHwNAAB3XyoaAHwNAAAaAD4NaP8aAKYMKv9rWSMaAKYMKv8aANALAAAaAKYM1gB9Uy8aAKYM1gAaAHwNAAAaAKYMKv93ZSpW+pv64gLfBZv64gKvBUj84gI6OkJW+pv64gKvBUj84gKG+kj84gI6OkKG+kj8Hv2vBUj8Hv3fBZv6Hv06OkKG+kj8Hv3fBZv6Hv1W+pv6Hv06OkLfBZv64gJW+pv64gJW+pv6Hv06OkLfBZv64gJW+pv6Hv3fBZv6Hv06OkKvBUj84gLfBZv64gLfBZv6Hv05OUGvBUj84gLfBZv6Hv2vBUj8Hv05OUGG+kj84gKvBUj84gKvBUj8Hv00NDuG+kj84gKvBUj8Hv2G+kj8Hv01NTxW+pv64gKG+kj84gKG+kj8Hv06OkJW+pv64gKG+kj8Hv1W+pv6Hv06OkIn+jUVgwIn+v8PgwJ+Hf8PgwKlra1+Hf8PgwJ+HQUVgwJhHPMVgwI6QlJhHPMVgwLl+vMVgwIn+jUVgwJCSlp+Hf8PgwJhHPMVgwIn+jUVgwI6QlIn+v8Pff0n+jUVff3l+vMVff06QlLl+vMVff1hHPMVff1+HQUVff1CSlp+HQUVff1+Hf8Pff0n+v8Pff06QlLl+vMVff1+HQUVff0n+v8Pff06QlJ+Hf8PgwIn+v8PgwIn+v8Pff01PEt+Hf8PgwIn+v8Pff1+Hf8Pff02PUx+HQUVgwJ+Hf8PgwJ+Hf8Pff06QlJ+HQUVgwJ+Hf8Pff1+HQUVff06QlJhHPMVgwJ+HQUVgwJ+HQUVff06QlJhHPMVgwJ+HQUVff1hHPMVff06QlLl+vMVgwJhHPMVgwJhHPMVff0wOUnl+vMVgwJhHPMVff3l+vMVff05QFAn+jUVgwLl+vMVgwLl+vMVff05QVEn+jUVgwLl+vMVff0n+jUVff05QVEn+v8PgwIn+jUVgwIn+jUVff05QVEn+v8PgwIn+jUVff0n+v8Pff05QVEBHPMVRwABHPMVuf8BHOEWuf8zOkgBHPMVRwABHOEWuf8BHOEWRwA1PEtDG/MVuf9DG/MVRwBDG+EWRwAxOEZDG/MVuf9DG+EWRwBDG+EWuf8yOEZDG/MVRwABHPMVRwABHOEWRwAyOUdDG/MVRwABHOEWRwBDG+EWRwAzOkkBHPMVuf9DG/MVuf9DG+EWuf8yOUcBHPMVuf9DG+EWuf8BHOEWuf8zO0kBHOEWRwABHOEWuf9DG+EWuf86QlIBHOEWRwBDG+EWuf9DG+EWRwA6QlJDG/MVRwBDG/MVuf8BHPMVuf8qMDtDG/MVRwABHPMVuf8BHPMVRwAqMDtc+/MVHgFc+/MVjwBc+xEXjwAxOEZc+/MVHgFc+xEXjwBc+xEXHgEyOUdu+vMVjwBu+vMVHgFu+hEXHgE4QFBu+vMVjwBu+hEXHgFu+hEXjwA5QVBu+vMVHgFc+/MVHgFc+xEXHgE0O0lu+vMVHgFc+xEXHgFu+hEXHgE2PUxc+/MVjwBu+vMVjwBu+hEXjwAxOEZc+/MVjwBu+hEXjwBc+xEXjwAyOEZc+xEXHgFc+xEXjwBu+hEXjwA6QlJc+xEXHgFu+hEXjwBu+hEXHgE6QlJu+vMVHgFu+vMVjwBc+/MVjwAsMj5u+vMVHgFc+/MVjwBc+/MVHgErMTxc+/MVcf9c+/MV4v5c+xEX4v4xOEZc+/MVcf9c+xEX4v5c+xEXcf8yOUdu+vMV4v5u+vMVcf9u+hEXcf84QFBu+vMV4v5u+hEXcf9u+hEX4v45QVFu+vMVcf9c+/MVcf9c+xEXcf8wN0Vu+vMVcf9c+xEXcf9u+hEXcf8yOUdc+/MV4v5u+vMV4v5u+hEX4v40O0pc+/MV4v5u+hEX4v5c+xEX4v41PEtc+xEXcf9c+xEX4v5u+hEX4v46QlJc+xEXcf9u+hEX4v5u+hEXcf86QlJu+vMVcf9u+vMV4v5c+/MV4v4sMj5u+vMVcf9c+/MV4v5c+/MVcf8rMTzAHGoS+v7AHCMTR//eHSMTR/8sMz/AHGoS+v7eHSMTR//eHWoS+v4vNkPAHCMTR//AHHATAADeHXATAAAsMj/AHCMTR//eHXATAADeHSMTR/8vNkPAHHATAADAHCMTuQDeHSMTuQAsMj/AHHATAADeHSMTuQDeHXATAAAvNkPAHCMTuQDAHGoSBgHeHWoSBgEtMz/AHCMTuQDeHWoSBgHeHSMTuQAwNkPAHGoSBgHAHLERuQDeHbERuQAtMz/AHGoSBgHeHbERuQDeHWoSBgEwNkTAHLERuQDAHGQRAADeHWQRAAAsMz/AHLERuQDeHWQRAADeHbERuQAvNkPAHGQRAADAHLERR//eHbERR/8tMz/AHGQRAADeHbERR//eHWQRAAAvNkPAHLERR//AHGoS+v7eHWoS+v4zOUXAHLERR//eHWoS+v7eHbERR/8vNkPeHbERR//eHWoS+v7eHSMTR/86QkreHSMTR//eHXATAADeHSMTuQA6QkreHSMTuQDeHWoSBgHeHbERuQA6QkreHbERuQDeHWQRAADeHbERR/86QkreHbERR//eHSMTR//eHSMTuQAICAjeHSMTuQDeHbERuQDeHbERR/8ICAjAHGoS+v7AHLERR//AHGQRAAAqMDzAHGQRAADAHLERuQDAHGoSBgEqMDzAHGoSBgHAHCMTuQDAHHATAAAqMDzAHHATAADAHCMTR//AHGoS+v4qMDzAHGoS+v7AHGQRAADAHGoSBgEqMDzAHGoSBgHAHHATAADAHGoS+v4qMDwmCgsKjwDHCXEHjwDkCtAHjwA3Nz7kCtAHcf/HCXEHcf8mCgsKcf82Nj6FCjUNjwAmCgsKjwDkCtAHjwAyMjnkCtAHcf8mCgsKcf+FCjUNcf8yMjmFCjUNjwDkCtAHjwCjCwsKjwAzMzqjCwsKcf/kCtAHcf+FCjUNcf8zMzqjCwsKjwACDDUNjwCFCjUNjwAuLjWFCjUNcf8CDDUNcf+jCwsKcf8uLjXHCXEHjwAmCgsKjwAmCgsKcf8sLDLHCXEHjwAmCgsKcf/HCXEHcf8sLDPkCtAHjwDHCXEHjwDHCXEHcf8zMzrkCtAHjwDHCXEHcf/kCtAHcf8zMzqjCwsKjwDkCtAHjwDkCtAHcf81NTyjCwsKjwDkCtAHcf+jCwsKcf81NTwCDDUNjwCjCwsKjwCjCwsKcf8xMTgCDDUNjwCjCwsKcf8CDDUNcf8tLTSFCjUNjwACDDUNjwACDDUNcf8qKi+FCjUNjwACDDUNcf+FCjUNcf8qKi8mCgsKjwCFCjUNjwCFCjUNcf8rKzEmCgsKjwCFCjUNcf8mCgsKcf8sLDI="
        const val GUN_Z_GAIN = 1.0f   // quanto confiar na profundidade (z) dos pontos da mão
        const val GUN_OFF_FRAMES = 4 // quadros com a mão aberta para a pistola sumir
        const val GUN_TABLE_LEN = 0.50f   // comprimento da pistola na mesa (a mesa tem 1,0 de lado)
        const val GUN_HOME_Z = 0.05f      // onde a pistola começa na mesa (z; x = 0 é o meio)
        const val GUN_EDGE = 0.38f        // até onde a pistola pode ser largada (longe da borda da mesa)
        const val GUN_TABLE_YAW = 0.35f   // giro inicial da pistola na mesa (radianos)
        const val GUN_DROP_Y = 0.22f      // altura de onde a pistola cai ao ser largada
        const val GUN_GRAB_MS = 600L      // a mão que fechou há menos que isso, em cima da pistola, pega ela
        const val GUN_PALM_REACH = 0.35f  // quanto da palma (fração) conta além do tamanho da pistola, no "pegar"
        const val DUMMY_MENU = 8     // jogo do humano voxel (só no mundo virtual)
        const val GAME_ICON = 7      // o jogo de empilhar blocos (abre pela lista de Jogos)

        // Câmera em primeira pessoa dos jogos de mesa: você olha para a mesa à sua frente, de cima para baixo.
        const val FP_EYE_Y = 0.90f        // altura dos seus olhos acima do tampo (mesa de lado 1,0)
        const val FP_EYE_Z = 1.35f        // distância dos olhos até o meio da mesa
        const val FP_PITCH0 = 0.55f       // quanto você olha para baixo (radianos, ~31 graus)

        // Jogo de física (teste). A física em si (atrito, quique, peso) fica no começo da classe PhysTable.
        const val PHYS_HANDS = 2            // quantas mãos empurram os objetos
        const val PHYS_PLANE_Y = 0.07f      // altura (em cima do tampo) em que a mão "toca" a mesa
        const val PHYS_BODY_H = 0.12f       // altura do quadrado e do disco
        const val PHYS_LIFT = 0.09f         // quanto o objeto sobe quando está na mão
        const val PHYS_GRAB_MS = 600L       // a mão que fechou há menos que isso, em cima do objeto, segura ele
        const val PHYS_SUBSTEP = 0.006f     // passo máximo da física (segundos)
        const val PHYS_HAND_FOLLOW = 28f    // quão rápido os pontos da mão na mesa acompanham a detecção
        const val PHYS_FINGER_R = 0.11f     // grossura do dedo (fração do tamanho da mão na mesa)
        const val PHYS_PALM_R = 0.27f       // grossura da palma (idem)
        const val PHYS_HS_MIN = 0.12f       // limites do tamanho da mão na mesa (unidades da mesa)
        const val PHYS_HS_MAX = 0.60f
        const val PHYS_CENTER_RATE = 3f     // objeto segurado vai se centralizando na palma (por segundo)
        const val PHYS_DISC_SEGS = 24       // fatias do disco no desenho
        // Jogo do robô (teste): valores para mudar
        const val ROB_PARTS = 21            // quantas peças tem o robô
        const val ROB_SCALE = 0.85f         // tamanho do robô na cena (a mesa dos outros jogos tem 1,0 de lado)
        const val ROB_Z = 0.45f             // onde o robô fica (z; maior = mais perto de você)
        const val ROB_HOLD_MS = 180L        // tempo com o sinal de paz nas duas mãos antes de valer
        const val ROB_LOST_MS = 260L        // o sinal pode sumir por esse tempo (detecção falhando) sem cancelar
        const val ROB_SPREAD = 1.0f         // quanto afastar as mãos (em tamanhos de mão) para desmontar
        const val ROB_NEAR = 0.8f           // para montar: juntar as mãos até estarem a isso (em tamanhos de mão) de onde estavam
        const val ROB_EASE = 6f             // quão rápido as peças vão e voltam (maior = mais rápido)
        const val ROB_PICK_R = 0.045f       // área mínima de pegar cada peça (fração da largura da tela)
        const val ROB_BOB = 0.006f          // quanto as peças balançam no ar

        /** Um colizor: entre os pontos a e b da mão, na fração t do caminho; k = 0 dedo (fino), 1 palma (grosso). */
        private fun col(a: Int, b: Int, t: Float, k: Int): FloatArray = floatArrayOf(a.toFloat(), b.toFloat(), t, k.toFloat())

        private fun buildPhysCols(): Array<FloatArray> {
            val l = ArrayList<FloatArray>()
            // Dedos: em cada osso, um colizor no começo e um no meio; mais um na ponta.
            for (f in 0 until 5) {
                val m = 1 + f * 4
                for (s in 0 until 3) {
                    l.add(col(m + s, m + s + 1, 0f, 0))
                    l.add(col(m + s, m + s + 1, 0.5f, 0))
                }
                l.add(col(m + 3, m + 3, 0f, 0))
            }
            // Palma: o pulso, a base do polegar, os 4 nós dos dedos e pontos entre eles.
            l.add(col(0, 0, 0f, 1))
            l.add(col(1, 1, 0f, 1))
            l.add(col(5, 5, 0f, 1))
            l.add(col(9, 9, 0f, 1))
            l.add(col(13, 13, 0f, 1))
            l.add(col(17, 17, 0f, 1))
            l.add(col(0, 5, 0.5f, 1))
            l.add(col(0, 9, 0.5f, 1))
            l.add(col(0, 13, 0.5f, 1))
            l.add(col(0, 17, 0.5f, 1))
            l.add(col(5, 9, 0.5f, 1))
            l.add(col(9, 13, 0.5f, 1))
            l.add(col(13, 17, 0.5f, 1))
            l.add(col(0, 1, 0.5f, 1))
            l.add(col(5, 13, 0.5f, 1))
            return l.toTypedArray()
        }

        val PHYS_COLS: Array<FloatArray> = buildPhysCols()

        // Formatos da barra.
        const val LAYOUT_HORIZONTAL = 0
        const val LAYOUT_ARC = 1
        const val LAYOUT_VERTICAL = 2
        const val LAYOUT_GRID = 3     // janela de vidro com os apps em grade (padrão)
        const val LAYOUT_WRIST = 4    // barra de ícones no pulso de uma das mãos
        const val LAYOUT_COUNT = 5
        val LAYOUT_ORDER = intArrayOf(LAYOUT_GRID, LAYOUT_HORIZONTAL, LAYOUT_ARC, LAYOUT_VERTICAL, LAYOUT_WRIST)   // ordem dos cartões
        const val OPT_MAX = 5         // maior número de cartões de escolha numa aba
        const val TAB_COUNT = 3       // abas das configurações: Mão, Menu e Mundo
        const val WORLD_COUNT = 2     // cartões da aba Mundo: Câmera e Mundo virtual

        // Mundo virtual (experimental): valores para mudar
        const val VW_EYE_H = 1.6f         // altura dos seus olhos acima do chão (metros)
        const val VW_CELL = 0.5f          // tamanho de cada quadrado do chão (metros)
        const val VW_RADIUS = 12f         // até onde o chão vai (metros); depois some no escuro
        const val VW_BANDS = 8            // degraus do "sumir ao longe" das linhas
        const val VW_MAX_SEGS = 2600      // pedaços de linha por degrau (no máximo)
        const val VW_NEAR = 0.05f         // o que fica mais perto que isso da câmera é cortado
        const val VW_PITCH0 = 0.30f       // sem o 3D: quanto a câmera olha para baixo (radianos)
        const val VW_FADE_NEAR = 0.6f     // o chão é mais claro até aqui (metros à sua frente)...
        const val VW_FADE_FAR = 9f        // ...e fica preto aqui
        const val VW_LINE_ALPHA = 165     // força das linhas do chão (0 a 255)
        const val VW_LINE_W = 1.3f        // grossura das linhas (pixels da imagem da câmera)
        val VW_FLOOR_COLOR = Color.rgb(46, 46, 50)   // cor do chão perto de você

        // Mão 3D do mundo virtual
        const val VH_HANDS = 2            // quantas mãos 3D (o MediaPipe acha até 2)
        const val VH_BONES = 16           // palma + 3 pedaços em cada um dos 5 dedos
        const val VH_ALPHA = 215          // transparência da mão 3D (0 a 255)
        const val VH_RIM_W = 2.8f         // grossura do contorno claro (pixels da tela)
        const val VH_HAND_FLIP = 1f       // se a mão aparecer "do avesso" (palma no lugar das costas), troque para -1f
        // Osso b vai da junta VH_BONE_A[b] até a junta VH_BONE_C[b] (pontos do MediaPipe). O osso 0 é a palma.
        val VH_BONE_A = intArrayOf(0, 1, 2, 3, 5, 6, 7, 9, 10, 11, 13, 14, 15, 17, 18, 19)
        val VH_BONE_C = intArrayOf(0, 2, 3, 4, 6, 7, 8, 10, 11, 12, 14, 15, 16, 18, 19, 20)
        // Mão "Hand (low poly)" de scribbletoad (https://sketchfab.com/3d-models/hand-low-poly-d6c802a74a174c8c805deb20186d1877),
        // licença CC BY 4.0. 398 vértices e 786 triângulos. Formato: quantidade de vértices e de triângulos (2 bytes cada);
        // os 21 pontos do MediaPipe no modelo; cada vértice (x, y, z em centésimos, 16 bits; osso 1, osso 2 e peso do
        // osso 1, 1 byte cada); cada triângulo (3 vértices, 16 bits).
        const val HAND_MODEL = "jgESAwAAAAAAAKT9//wRBMH6U/kJCYL8B/ELDb39KOyxEH70b+7XC8vyRuiiC1LyneSrDD/xIOKSDXD0ze86BkXxU+nxBrnweORaB2Hvc+DfB8/w0+53Aovwe+dLAkXwFuSWAqrve+HVAlbxb+6V/X/wB+r1/OXvROew/D/vCuWP/Pnu1uX3AgsA//zubub4AgsK1Ajvvej+AgoL1A7vX+XyAgsM6hDv+ehQ/Q4A/xjviOg9/Q4A/yPv8OYj/A8O1CXvmOln/Q4N1CrvXeZqAQsK1CrvQunw+w4A/yvvveV2AQsA/y3v1+cN/Q4PyDHvXeUE/A8A/zXvYuhoAQoL1Dvv6+n9+w4N1D3viee6+w4P1D3vhOTjAgsMpD/vCuWP/A8A/0bvE+ff/A8O5krv8uWl+w8O1E7v3+je+w4A/1HvwunmAgoA/1rvrOAtBwkA/17vPOVzAQsM6mHvc+DfBwkA/2HvaOMOAgwL6mnv2OvS/Q0O1G7viulNAQoA/3HvsePSAgwL5nbv/OOIAQwLqoPvluIABwkA/4vvNeGdBgkA/4/vQeVy/A8A/5nvueDMBwkA/5nvteEgAgwA/5vvwOTJBwkI1J/vo+pFAQoA1KDv2urIAgoA5qbvNOUd/Q8A/6fvQuXLBwgJ1Krve+HVAgwA/63vRuKlAQwL6q7vFuxI/A0O1LLvcucFBggA/7XvIONjBgkI6rXvrezr/Q0A1Lfv6uLMBwkA/7nvo+gHBggH1Lvv1uPQBwkA/77vAeVDBggJ1MDv2ue0BwgA/8HvsuZu/Q8OzM7vfeQ2BgkIv9Pv3uXEBwgA/9Tv7eisBwgH1Nzv5+xg/A0A1OPvkOYjBAsK1OPvtuB2CAkA/+nvp+UuBggA//DvAuYdBAsA//Dvc+OEAwwL5vnvZ+0N/gANsvnvs+nHBQcAzPvv2eW1+w8OzP7vu+GzAgwA/wDwheUdBAsM6gbwzOFtAwwA/w7wr+V1/Q8O5hPwkOgtBAoL1BXwQugs/g4A/xfws+7gAgAKyBfw/uluBwcIxhrwSOlc/g4N1CPwre2C/AAN1CTwsug+/g4A/znwNOfh/Q4PyDnwj+KGCAkA/zvwNevb/g0O1DzwgeeY+w4PzEjwpukpBAoA/1Pw/eC2BgkA/1fwZ/DiAgAB/1jwH+TyAwwLtmDwa+K/AwwA/2Hw0+5IAQAK22Tw3ejA+w4A/2TwluomBAoA1GvwRuLJAQwLzHLwROG7CAkA/3XwWunU+w4A/3jwieUa/A8O34DwEewH/w0A6onw/ens+w4N6orwD+R6AQsMso3wBeZvAQsA/43wrOXE/A8Ov47wP+9b/gAN7ZPwd+WIAQsM6pTwnOZ9AQsK6pvwMehvAQoLv6Tw4+xG/w0Av6nwyeJEBgkI5sLw/PBv/gAB/8fwoOT3CAkIv9nwqOA8BwkA/9vwE+4gBAAKzNzwKePpCAkA/93wde/H/AAB/+Pw5O8MAQAB/+PwO+c5/Q4P6uTwsew1/A0A6uXwqO64/wANzOXw8eDbBwkA/+jwUOL0AgwL1OjwH+XmCAgJ6uvwV+k/AQoA/+3wzes0/A0Ov/Lwqehp/A4A//bwF+JdAgwL3/rwfOhQ/Q4A/wPxSeLODAYA/wPxve9cAAAB/wTxHumA/A4A/wzx4+IvDAYF1A7xUOdK/A4PyA/xKuYgAwsA/w/xo+UqAwsA/xHxdOfUCAgA/xPxseYoAwsKvxPx/ehr/Q4A/xXxtOXnCAgA/xfxpOmc/A4N1Bnx4O3YBgAHyBnxUuQrBggJqhnxHORAAwsM1BvxleU4AgsA/xvxF+YzAgsA/xzxrOYtAgsK1B/xf+mM/Q4NvyXxp+0OBQAH2yrxjejaCAgH1CrxOuRzDAYF1DHxXuogAQoAzzjxuOTGCwUG1D3x4eQYBggJ6j/xIOKSDQYA/0bxo++OBgAB/0rxZe1f/AANv07xwu7JBAAB/07x5+45BAAB/17xFOROAgsMyF/xfOaJCwUA/2fxyeIhCAkI1GfxEegoAgoL1Grx9+WACwUA/2vxguURBggA/2vxCOfGBQgA/3Lx7+rp/Q0O6nTxSuhSAwoL6njxremYCAcAzILxL+itBQgH6obxNOI6DQYA/4fxIOdlCwUE1Inxj+QvDQYF5orxMOve/A0O1I7xc+UmDQUGto/xTuYRDQUG6pjxm+IZBwkI25zxz+YLDQUA/53xg/C+/AAB/7PxfvEZBAAB/7rxJekRAgoA/7vxTuTfBggJ1MLxTulLAwoA/8TxPOl0BQcIyMXxaOTiBwgJ1MnxaufzDAUE1Mvx4uv9/A0A6tHxPPJ3AAAB/9TxIekBCwQF1NXxQ/HTBAAB/9jxyus1/g0A/9/x1OTTBggA/+HxjuImDAYFzOHx8OTABwgA/+TxUeq8CgQA/+TxKvItAQAB//fxh+6z/AAB//7xteZqBggA/wTypux+/g0AzAjybuXFBggA/wzyZ+IFDgYA/w/yR+o+AwoAzA/ykemZDAQF1BLyM+4KAQAK5hLy9exO/Q0AvxPyfuXTBwgA/xjyPuoTAgoA1BryzudqBggH1CzyMuTNDQYF5jLy0fLXAgAB/zXyqepSDAQA/zjyeetlCgQA1EvybORrCwUGzE3y++bQBwgA/1vy2e3G/gAN1GbyDujIBwgHv3ryl/I4BgAB/3zyN+KQDAYF34Xyg+1QAwAK1Ifyqe67AAAB/4zy2OvcCwQA5o/yXu39BwAHspry7OITDgYA/5/yGO3BBAAHzKHydu+4/AAB/6ryw+UxCwUA/6vyguIoDQYF1Ljy7egfBgcI1L7yeu5S/wAB/8Hyl+4ICAAH78nyu/Ni/gAB/8zyUOYRCwUA/9zywOQCDgYFtt3y8O0XAgAK1Oby7u2X/QAN6vTyNOb5DQUG6vTyK+5yAwAB//ny7+b5CgUE6gjzIfGjBwAB/w3zHumIBwcA4w/z6e1HCQAE2xLzsubdDQUA/xnzz+iPCgQFvxnzS+e6DQUE1B3z5O1oBAAB/zHzfe6tCAAB/1PzDuokCgQA/1/zOeQMDAUGyGXzbOQYDQUG1GXzAvFjCAAB/2fz9O7TCgAEyG/zw+W+CwUA/3nzvPCCCgAB/5Dz/eq8CQQAz5LzR+alCwUA/5Lz5eZ0CwUE1JPzZvN2/AAB/5nzeOl7DQQF1KHzyOxUBwcAv7Dz6OW4DAUA/7Tzre7NAQAB/8fzbuaLDAUA/8rzEO2/BQcAv9HznepODQQA/9bzAud4DAUEv/jzse6P/QAB/w30su1aBwAH1Bn0FPbQAQAB/y30qej6CgQF1D/0zuvfDAQA1Eb0hPKvCQAB/1H0q/V8BQAB/1z0x+m4CgQA/3r0Te3+CAAE5oT06u1VCAAB/4z0DO6gBQAH8Y70D+kUDAQF6pP0+/UM/gAB/570ueo3CgQA1K/0nPJD/AAB/9v0MOr9CwQA/zj1IOt+CwQAzFH1f/VG/AAB/1L1BO/fCwAEzG71TfFd/QAB/7r1P/XpCAAB4rz1M+2GCQAE1Pz1F/BqCwAB/w/2HPkoAQAB/0r2Yu7zCAAB/1r2yfCDAQAB/3P24PQS/AAB/372yO3ZCgAE1Kr2+/GtCgAB/6r2BvmiBAAB67X26fiS/QAB/wj3O/ir+wAB/0D34e4/CgAB/2P3lvD1BAAB/3L3rvMx/QAB/+X34vivBwABwzz4V/BkBwAC6Dz4NvQ7CgAC1T74h/DICQAC6G/4Wvef+wAB/5n4z/v7/AAB/6D49fyKAAAB/7z4K/NoAQAB/zn5iPqW+wAB/0b51fz/AwAB3E752PFkCQACvmf5p/Xf/AAB/6/5FfVICgACjuH5WP2R/AAB//b54/hDCQABtSb6nfLZCQAChi76dvKFBwAC1FP6mP7X/wAB/2L6fPP5BAAB/776ffK7CgIDstX6e/yFBgABwN/6i/SHCwIAqvD6QfU/AAAB/xD7JvJHCwIDjBj71PvS+wAB/yX7r/NgDAIDlUP7bvAQDgMC0kf79PBmDQMCnFL7QvlO/AAB/1T7z+9sDgMA/1j7T/eq/QAB/2H7BP+T/AAB/5X7Vu/rDAMC46D74v5FAwAB3Kz7ZPAxDAMCrbr7g+7HDwMA/7/7jwBv/wAB/9f7qO4+DQMA/9f7mfitCQACjN37m/v7BwABrun7KfJACAACqfX7BPWUAgAB/zr8dO24DgMA/1j8L/KPCQIAm238Au0WEQMA/278gO5gEAMA/3D8r/E0CgMCgqX8kuyNEAMA/8T8OP2W+wAB/9D8MfZCDAIAmtL8V/XnDAIDl+j8Fe20EQMA/+z8q++6CwMCsff8h/dI/wAB/wn95O5aDAMC3w39IfILDgMCnBz9PfqACAABoiv9D+7kDAMA/zP9D/6ZBQAByTr9YfGkDgMCzlP9nfD4DgMA/1n97AC6AgAB6V/9se9sDwMA/3z9kuxgDgMA/4T9BvMPBgAB/5j92u4oEAMA/6D9B/pu/gAB/6b9SvcrAQAB/7398uxpEQMA/739KOyxEAMA/+j9O+3qEQMA/0L+JfDvCwMCqFH+m++FDAMA/1/+SPT2AwAB/4n+9O4FDQMA/6X+mO73DwMA/7f+qe1HDgMA/8L+jexNEAMA/8v+V+1rEQMA/87+uQWJ/QAB/9v+nPEzDQMCqev+GPP3CQIDgg//BfHJDQMC1yH/cPAqDgMA/yL/6ft//QAB/yL/V+2TEAMA/yr/qv+gBAAB5jr/2+4nDwMA/z//uPSgCwIDiEP/afiVCAACklj/0QSV+gAB/2T/c/YQAwAB/3X/oPXKCgIAnIH/FfSECAACkYH/KPrPBgABt5z/ifnXAQAB56n/ufuBBQABvysAmfVhBgAC0isAxAXPAQAB/0AA3/dIBAAB390AFPw4AQAB/w4Bgf0rBAAB44YBngKN+QAB/zUCfQTlAwAB/70DWQFg+wAB/y4FRAKhAgAB/60FBQHO/gAB/88ABQEUAc8AFAEGAQYBAgHIAAYByADPAAIBDAHdAAIB3QDIAMgA3QCyAMgAsgC6AC8BJQEtAS8BLQEyASMBNwEsASMBLAEdAR0BLAEpAR0BKQEXARcBKQEoARcBKAEeAS8BOAFUAS8BVAFJAQQBEgHxAAQB8QDTABABGwESARABEgEEATIBNgE4ATIBOAEvATgBPAFVATgBVQFUATYBOgE8ATYBPAE4AU4BUQE6AU4BOgE2AVUBewF/AVUBfwFUAXsBdAGAAXsBgAF/AfEA5wDKAPEAygDTAOcA7AAJAecACQEIAdMAyQD+ANMA/gAEAQQB/gAPAQQBDwEQAcoAuQDJAMoAyQDTAPQA7QC5APQAuQDKAMkAwQD4AMkA+AD+AP4A+AALAf4ACwEPAbkAswDBALkAwQDJAO0A6QCzAO0AswC5AMEAsADqAMEA6gD4APgA6gD/APgA/wALAbMAogCwALMAsADBAOkA5ACiAOkAogCzAF0BNwFKAV0BSgGDAUQBYAFHAUQBRwE0ATQBRwFCATQBQgEwAVQBfwF8AVQBfAFJAbAAqADoALAA6ADqAOoA6AD8AOoA/AD/AKIAlwCoAKIAqACwAOQA3gCXAOQAlwCiAKgApgDiAKgA4gDoAOgA4gD6AOgA+gD8AJcAmgCmAJcApgCoAN4A2ACaAN4AmgCXAKYApQDfAKYA3wDiAOIA3wDvAOIA7wD6AJoAjwClAJoApQCmANgAywCPANgAjwCaAN8A1QDZAN8A2QDvAMsAtwB7AMsAewCPAHQBUQFOAXQBTgGAATwBPgFaATwBWgFVAToBRQE+AToBPgE8AVEBVwFFAVEBRQE6AVUBWgFzAVUBcwF7AXsBcwFqAXsBagF0AXQBagFXAXQBVwFRAQUB8ADsAAUB7ADzAAUB8wAWAQUBFgEcAc8A5QDwAM8A8AAFAfAA5QDcAPAA3ADsAJIA3ADlAJIA5QDPAM8AtACUAM8AlACSAKoAtADPAKoAzwDIAFEAlQCqAFEAqgDIALQAqgCVALQAlQCUAMgAugBsAMgAbABRALoAsgB5ALoAeQBsALIA3QBmALIAZgB5AAwBEQH3AAwB9wDdAN0A9wCpAN0AqQBmAAEBCQHsAAEB7ADcALcAywDuALcA7gDQAO4AywDYAO4A2ADyAPIA2ADeAPIA3gD1APUA3gDkAPUA5AD2APYA5ADpAPYA6QADAQMB6QDtAAMB7QAHAQcB7QD0AAcB9AANAfQACAEVAfQAFQENAdkA1QChANkAoQDQAI0AowClAI0ApQCPAMcA3wClAMcApQCjAHgAewChAHgAoQCRAL8AxwCjAL8AowCRAJEAowCNAJEAjQB4AI0AjwB7AI0AewB4AMcAvwDVAMcA1QDfAAkBAQEKAQkBCgEYAZUA4wDrAJUA6wCUABEBDAEeAREBHgEfAQwBAgEXAQwBFwEeAQIBBgEdAQIBHQEXAREBGgEOAREBDgH3APcADgHXAPcA1wCpAB8BJwEaAR8BGgERAdsA0gBsANsAbAB5ABYBIAEmARYBJgEcASABGAEkASABJAEmARgBCgEhARgBIQEkAQoB6wDjAAoB4wD7AOcA8QDzAOcA8wDsAPEAEgEWAfEAFgHzABYBEgEbARYBGwEgAdkA0ADuANkA7gDvAO8A7gDyAO8A8gD6APoA8gD1APoA9QD8APwA9QD2APwA9gD/AP8A9gADAf8AAwELAQsBAwEHAQsBBwEPAQ8BBwENAQ8BDQEQAQ0BFQEbAQ0BGwEQAbcA0AChALcAoQB7AL8AkQChAL8AoQDVAOcACAH0AOcA9ADKACABGwEVASABFQEYARgBFQEIARgBCAEJAZ8A1ACEAJ8AhABHAOYA+QDUAOYA1ACfAIQAiwA+AIQAPgBHAIsAlADrAIsA6wDWAEcANgCMAEcAjACfAJ8AjADOAJ8AzgDmAD4ALwA2AD4ANgBHAK4AoAAvAK4ALwA+ADYAMgB/ADYAfwCMAIwAfwDMAIwAzADOAC8AKwAyAC8AMgA2AKAAnAArAKAAKwAvADIANQCCADIAggB/AH8AggDEAH8AxADMACsAOgA1ACsANQAyAJwAmwA6AJwAOgArADUAJwByADUAcgCCAIIAcgC4AIIAuADEADoAMQAnADoAJwA1AJsAkAAxAJsAMQA6ACcAIwBnACcAZwByAHIAZwCvAHIArwC4ADEANAAjADEAIwAnAJAAhQA0AJAANAAxACMAMABqACMAagBnAGcAagCYAGcAmACvADQALAAwADQAMAAjAIUAZQAsAIUALAA0AGoAWABwAGoAcACYAGUAUAAfAGUAHwAsAFAAZQCnAFAApwBoAKcAZQCFAKcAhQCsAKwAhQCQAKwAkAC2ALYAkACbALYAmwC+AL4AmwCcAL4AnAC8ALwAnACgALwAoADGAMYAoACuAMYArgDaAK4A1gD9AK4A/QDaAHAAWAAhAHAAIQBoAB4ALgAwAB4AMAAsAEwAagAwAEwAMAAuABYAHwAhABYAIQAYADkATAAuADkALgAYABgALgAeABgAHgAWAB4ALAAfAB4AHwAWAEwAOQBYAEwAWABqAIsAhACSAIsAkgCUAIQA1ADcAIQA3ACSANwA1AD5ANwA+QABAXAAaACnAHAApwCYAJgApwCsAJgArACvAK8ArAC2AK8AtgC4ALgAtgC+ALgAvgDEAMQAvgC8AMQAvADMAMwAvADGAMwAxgDOAM4AxgDaAM4A2gDmANoA/QD5ANoA+QDmAFAAaAAhAFAAIQAfADkAGAAhADkAIQBYAIsA1gCuAIsArgA+AAEB+QD9AAEB/QAKAQoB/QDWAAoB1gDrAFYAaQBGAFYARgAlAMAA0QBpAMAAaQBWAEYAVAAkAEYAJAAlAFQAbADSAFQA0gDCACUAFQBPACUATwBWAFYATwCtAFYArQDAACQAGwAVACQAFQAlAI4AcwAbAI4AGwAkABUAAgBEABUARABPAE8ARACeAE8AngCtABsADQACABsAAgAVAHMAYwANAHMADQAbAAIAAQA4AAIAOABEAEQAOACAAEQAgACeAA0ACAABAA0AAQACAGMAYgAIAGMACAANAAEAAAA7AAEAOwA4ADgAOwB9ADgAfQCAAAgACgAAAAgAAAABAGIAXgAKAGIACgAIAAAAAwBBAAAAQQA7ADsAQQB+ADsAfgB9AAoAFwADAAoAAwAAAF4AYQAXAF4AFwAKAAMAEABSAAMAUgBBAEEAUgCGAEEAhgB+ABcAHQAQABcAEAADAGEAXQAdAGEAHQAXAFIAUwBxAFIAcQCGAF0AVwApAF0AKQAdAFcAXQCWAFcAlgB2AJYAXQBhAJYAYQCHAIcAYQBeAIcAXgCIAIgAXgBiAIgAYgCJAIkAYgBjAIkAYwCZAJkAYwBzAJkAcwCrAKsAcwCOAKsAjgDFAI4AwgDgAI4A4ADFAHEAUwBAAHEAQAB2ABkAHAAQABkAEAAdADwAUgAQADwAEAAcACIAKQBAACIAQAAoAEIAPAAcAEIAHAAoACgAHAAZACgAGQAiABkAHQApABkAKQAiADwAQgBTADwAUwBSAFQARgBRAFQAUQBsAEYAaQCVAEYAlQBRAJUAaQDRAJUA0QDjAHEAdgCWAHEAlgCGAIYAlgCHAIYAhwB+AH4AhwCIAH4AiAB9AH0AiACJAH0AiQCAAIAAiQCZAIAAmQCeAJ4AmQCrAJ4AqwCtAK0AqwDFAK0AxQDAAMUA4ADRAMUA0QDAAFcAdgBAAFcAQAApAEIAKABAAEIAQABTAFQAwgCOAFQAjgAkAOMA0QDgAOMA4AD7APsA4ADCAPsAwgDSAGQAbwBgAGQAYAA9AL0AzQBvAL0AbwBkAGAAawBJAGAASQA9AGsAqQDXAGsA1wC7AD0ALQBbAD0AWwBkAGQAWwC1AGQAtQC9AEkANwAtAEkALQA9AJMAbgA3AJMANwBJAC0AGgBNAC0ATQBbAFsATQCdAFsAnQC1ADcAKgAaADcAGgAtAG4AdAAqAG4AKgA3ABoABwBIABoASABNAE0ASACKAE0AigCdACoADgAHACoABwAaAHQAXAAOAHQADgAqAAcABABKAAcASgBIAEgASgCBAEgAgQCKAA4ACQAEAA4ABAAHAFwAWQAJAFwACQAOAAQABQBFAAQARQBKAEoARQB3AEoAdwCBAAkAFAAFAAkABQAEAFkAVQAUAFkAFAAJAAUACwBLAAUASwBFAEUASwBtAEUAbQB3ABQADwALABQACwAFAFUATgAPAFUADwAUAEsAQwBfAEsAXwBtAE4APwATAE4AEwAPAD8ATgB8AD8AfABaAHwATgBVAHwAVQB1AHUAVQBZAHUAWQB6AHoAWQBcAHoAXACDAIMAXAB0AIMAdACkAKQAdABuAKQAbgCxALEAbgCTALEAkwDDAJMAuwDhAJMA4QDDAF8AQwAgAF8AIABaAAYAEgALAAYACwAPADMASwALADMACwASAAwAEwAgAAwAIAARACYAMwASACYAEgARABEAEgAGABEABgAMAAYADwATAAYAEwAMADMAJgBDADMAQwBLAGsAYABmAGsAZgCpAGAAbwB5AGAAeQBmAHkAbwDNAHkAzQDbAF8AWgB8AF8AfABtAG0AfAB1AG0AdQB3AHcAdQB6AHcAegCBAIEAegCDAIEAgwCKAIoAgwCkAIoApACdAJ0ApACxAJ0AsQC1ALUAsQDDALUAwwC9AMMA4QDNAMMAzQC9AD8AWgAgAD8AIAATACYAEQAgACYAIABDAGsAuwCTAGsAkwBJANsAzQDhANsA4QAAAQAB4QC7AAABuwDXANsAAAH7ANsA+wDSAPsAGQEhAfsAIQEKAQABEwEZAQABGQH7ABMBAAHXABMB1wAOATMBSwEyATMBMgEtARMBIgEqARMBKgEZAQ4BGgEiAQ4BIgETAUsBYwGAAUsBgAFOAWMBSwEzAWMBMwE1AVgBZgFMAVgBTAE5AYQBhgGBAYQBgQF8AUwBbAFjAUwBYwE1ATABQgFTATABUwE7AYsBdwFTAYsBUwGJAUIBRwFyAUIBcgF9AUcBYAGFAUcBhQFyAWABeQGKAWABigGFAXkBiAGMAXkBjAGKAYgBhwGNAYgBjQGMAYcBdwGLAYcBiwGNASEBNQEzASEBMwEkASEBGQEqASEBKgE1AS0BJgEkAS0BJAEzARQBIwEdARQBHQEGATEBIwEUATEBFAElASUBFAEFASUBBQEcAYgBeQFdAYgBXQGDAVoBXgF1AVoBdQFzAXMBdQFrAXMBawFqAT4BPQFeAT4BXgFaAUUBQwE9AUUBPQE+AV4BXwF2AV4BdgF1AXUBdgFtAXUBbQFrAT0BQAFfAT0BXwFeAUMBSAFAAUMBQAE9AV8BYQF6AV8BegF2AXYBegFvAXYBbwFtAUABRgFhAUABYQFfAUgBTQFGAUgBRgFAAXoBeAFwAXoBcAFvAU0BUgFPAU0BTwFGAVIBTQFiAVIBYgFoAWIBTQFIAWIBSAFcAVwBSAFDAVwBQwFZAVkBQwFFAVkBRQFXAXABeAFnAXABZwFoAVABZAFhAVABYQFGAW4BegFhAW4BYQFkAVYBTwFnAVYBZwFpAXEBbgFkAXEBZAFpAWkBZAFQAWkBUAFWAVABRgFPAVABTwFWAW4BcQF4AW4BeAF6AXABaAFiAXABYgFvAW8BYgFcAW8BXAFtAW0BXAFZAW0BWQFrAWsBWQFXAWsBVwFqAVIBaAFnAVIBZwFPAXEBaQFnAXEBZwF4AWABRAFdAWABXQF5ASMBMQFKASMBSgE3AYgBgwGCAYgBggGHAWUBPwErAWUBKwE7ATABKAEpATABKQE0ATQBKQEsATQBLAFEAUQBLAE3AUQBNwFdAR8BHgEoAR8BKAErATIBSwFOATIBTgE2ASUBHAEmASUBJgEtAUwBZgF+AUwBfgFsAS8BSQExAS8BMQElAScBPwFBAScBQQEuAWYBggGGAWYBhgF+ATEBSQFbATEBWwFKAScBHwErAScBKwE/AUwBNQEqAUwBKgE5ATkBKgEiATkBIgEuAS4BIgEaAS4BGgEnAWMBbAGEAWMBhAGAAWwBfgGGAWwBhgGEAXwBfwGAAXwBgAGEAYYBggGDAYYBgwGBAVsBSQF8AVsBfAGBAVsBgQGDAVsBgwFKASsBKAEwASsBMAE7AWUBggFmAWUBZgFYAYcBggFlAYcBZQF3AT8BZQFYAT8BWAFBAUEBWAE5AUEBOQEuAXcBZQE7AXcBOwFTAVMBQgF9AVMBfQGJAQ=="
        const val WRIST_HOLD_MS = 500L   // menu no pulso: se a mão some, espera isso antes de passar para outra mão
        const val TILT_MAX = 0.17f    // inclinação máxima das janelas (radianos, ~10 graus)
        const val ARC_SPREAD = 50f    // barra em arco: abertura de cada lado, em graus

        // Estilos da mão.
        const val STYLE_NORMAL = 0
        const val STYLE_QUEST = 1
        const val STYLE_COUNT = 2
        const val QUEST_ALPHA = 175   // transparência da mão estilo Meta Quest (0 a 255)
        val QUEST_RIM = Color.rgb(228, 238, 255)    // borda clara
        val QUEST_BODY = Color.rgb(150, 172, 210)   // corpo azul acinzentado
        const val MAX_HANDS = 4
        const val NONE = -1
        const val HANDLE = ICON_COUNT          // barrinha que move a barra
        const val PANEL_HANDLE = ICON_COUNT + 1  // barrinha que move o menu aberto
        const val PANEL_CONTENT = ICON_COUNT + 2 // pinça dentro do YouTube (clicar/rolar)
        const val GAME_BLOCK = ICON_COUNT + 3    // pinça segurando um bloco do jogo
        const val GAME_RESET = ICON_COUNT + 4    // pinça no botão de reiniciar o jogo
        const val GAME_ORBIT = ICON_COUNT + 6    // pinça na mesa do jogo (arrastar gira a mesa)
        const val SET_OPT = ICON_COUNT + 5       // pinça num cartão de escolha das configurações
        const val SET_TAB = ICON_COUNT + 7       // pinça numa aba das configurações
        const val PILL = ICON_COUNT + 8          // pinça no botão ••• de uma janela
        const val DOT = ICON_COUNT + 9           // pinça na bolinha que fecha a janela
        const val POP = ICON_COUNT + 10          // pinça num item da lista do •••
        const val APP_TILE = ICON_COUNT + 11     // pinça num jogo da lista de Jogos
        const val TABLE_BACK = ICON_COUNT + 12   // pinça no botão de voltar (jogos de mesa)
        const val PANEL_CORNER = ICON_COUNT + 13 // pinça no cantinho do menu (aumentar/diminuir)
        const val MIC_BTN = ICON_COUNT + 14      // pinça no microfone do YouTube (pesquisa por voz)
        const val ROBOT_PART = ICON_COUNT + 15   // pinça numa peça do robô (jogo do robô)
        const val PANEL_SCALE_MIN = 0.5f         // menor tamanho do menu (metade do padrão)
        const val PANEL_SCALE_MAX = 2.2f         // maior tamanho do menu

        // Jogo 3D de empilhar blocos (a mesa tem 1,0 de lado).
        const val GAME_BLOCKS = 5
        const val GAME_BH = 0.12f         // altura de cada bloco
        const val TABLE_HALF = 0.5f       // metade do lado da mesa
        const val TABLE_TH = 0.07f        // grossura do tampo da mesa
        const val TABLE_LEG = 0.40f       // altura das pernas (do chão até o topo do tampo)
        val TABLE_PLANK = floatArrayOf(1.0f, 0.94f, 1.04f, 0.97f, 1.02f)   // tom de cada tábua do tampo
        const val GAME_ASPECT = 0.80f     // altura / largura da janela do jogo
        const val GAME_GRAVITY = 3.0f
        const val GAME_SLIDE = 0.5f       // velocidade de quem escorrega da ponta de outro bloco
        const val GAME_CARRY_Y = 0.55f    // altura da base do bloco quando você o segura
        const val GAME_BAR_Y = 0.80f      // a barra desce até aqui ao abrir o jogo
        const val GAME_DIST = 2.6f        // distância da câmera até a mesa
        const val GAME_SCALE = 0.50f      // tamanho da mesa na janela (fração da largura, por unidade)
        const val GAME_TARGET_Y = 0.22f   // altura do ponto para onde a câmera olha
        const val GAME_YAW0 = 0.45f       // giro inicial da câmera (radianos)
        const val GAME_ELEV0 = 0.70f      // inclinação inicial da câmera (radianos, ~40 graus)
        const val GAME_ELEV_MIN = 0.30f
        const val GAME_ELEV_MAX = 1.30f
        const val HEAD_GAIN = 1.0f        // 1 = virar a cabeça 90 graus mostra a mesa de lado
        const val ORBIT_YAW_PER_PANEL = 3.0f    // arrastar a largura da janela gira ~170 graus
        const val ORBIT_ELEV_PER_PANEL = 1.5f
        const val PI_F = 3.1415927f
        const val TWO_PI_F = 6.2831855f
    }
}

/**
 * Física 2D do jogo "Física" (teste): um quadrado e um círculo (disco) deslizando numa mesa de lado 1,0
 * (x e z vão de -0,5 a 0,5). Os dois têm posição, giro, velocidade e velocidade de giro, batem nas bordas da
 * mesa, um no outro e nos "colizores" da mão (círculos que a tela preenche a cada quadro com os dedos e a palma).
 * Uma mão fechada pode segurar um corpo: ele passa a seguir a mão (sem física própria) e, ao soltar, sai
 * com a velocidade da mão (arremesso).
 * Kotlin puro (sem Android), por isso dá para testar fora do celular.
 */
internal class PhysTable {
    val x = FloatArray(2)
    val z = FloatArray(2)
    val vx = FloatArray(2)
    val vz = FloatArray(2)
    val ang = FloatArray(2)
    val w = FloatArray(2)
    val lift = FloatArray(2)                       // altura do corpo acima do tampo (quando segurado, sobe um pouco)
    val size = floatArrayOf(SQ_HALF, DISC_R)       // metade do lado (quadrado) / raio (círculo)
    private val im = floatArrayOf(1f / SQ_MASS, 1f / DISC_MASS)
    private val ii = floatArrayOf(
        1f / (SQ_MASS * (2f * SQ_HALF) * (2f * SQ_HALF) * 2f / 12f),
        1f / (0.5f * DISC_MASS * DISC_R * DISC_R)
    )

    // Quem está segurando cada corpo (-1 = ninguém) e para onde ele deve ir.
    val heldBy = intArrayOf(-1, -1)
    val holdX = FloatArray(2)
    val holdZ = FloatArray(2)
    val holdAng = FloatArray(2)
    val holdAngOn = BooleanArray(2)
    private val holdVX = FloatArray(2)
    private val holdVZ = FloatArray(2)
    private val holdW = FloatArray(2)

    // Colizores da mão (preenchidos de fora a cada passo): posição, raio, velocidade e de qual mão são.
    var hcN = 0
    val hcX = FloatArray(HC_MAX)
    val hcZ = FloatArray(HC_MAX)
    val hcR = FloatArray(HC_MAX)
    val hcVX = FloatArray(HC_MAX)
    val hcVZ = FloatArray(HC_MAX)
    val hcOwner = IntArray(HC_MAX)

    // Resultado de um contato (usado por vários testes).
    private var cpX = 0f
    private var cpZ = 0f
    private var cnX = 0f
    private var cnZ = 0f
    private var cPen = 0f

    fun reset() {
        x[0] = -0.22f; z[0] = 0.10f; ang[0] = 0.35f
        x[1] = 0.22f; z[1] = -0.05f; ang[1] = 0f
        for (i in 0..1) {
            vx[i] = 0f; vz[i] = 0f; w[i] = 0f; lift[i] = 0f
            heldBy[i] = -1
            holdVX[i] = 0f; holdVZ[i] = 0f; holdW[i] = 0f
            holdAngOn[i] = false
        }
        hcN = 0
    }

    /** Raio usado para ver se a mão está "em cima" do corpo (o quadrado conta o canto). */
    fun reach(i: Int): Float = if (i == 0) size[0] * 1.3f else size[1]

    /** Passa a segurar o corpo i com a mão h. */
    fun grab(i: Int, h: Int) {
        heldBy[i] = h
        vx[i] = 0f; vz[i] = 0f; w[i] = 0f
        holdX[i] = x[i]; holdZ[i] = z[i]; holdAng[i] = ang[i]
        holdVX[i] = 0f; holdVZ[i] = 0f; holdW[i] = 0f
    }

    /** Solta o corpo i: ele sai com a velocidade que vinha tendo na mão. */
    fun release(i: Int) {
        if (heldBy[i] < 0) return
        heldBy[i] = -1
        var sx = holdVX[i]
        var sz = holdVZ[i]
        val sp = hypot(sx, sz)
        if (sp > MAX_SPEED) {
            sx *= MAX_SPEED / sp
            sz *= MAX_SPEED / sp
        }
        vx[i] = sx
        vz[i] = sz
        w[i] = holdW[i].coerceIn(-MAX_SPIN, MAX_SPIN)
    }

    /** Um passo curtinho (dt em segundos, uns 0,004 a 0,008). */
    fun substep(dt: Float) {
        // Corpos segurados: seguem o alvo da mão (suave) e guardam a velocidade, para o arremesso.
        for (i in 0..1) {
            if (heldBy[i] < 0) continue
            val k = min(1f, dt * HOLD_FOLLOW)
            val ox = x[i]
            val oz = z[i]
            x[i] += (holdX[i] - x[i]) * k
            z[i] += (holdZ[i] - z[i]) * k
            if (holdAngOn[i]) {
                val oa = ang[i]
                ang[i] += wrapAngle(holdAng[i] - ang[i]) * k
                val iw = wrapAngle(ang[i] - oa) / dt
                holdW[i] += (iw - holdW[i]) * min(1f, dt * 25f)
            } else {
                holdW[i] += (0f - holdW[i]) * min(1f, dt * 25f)
            }
            val lim = TABLE_HALF - reach(i)
            x[i] = x[i].coerceIn(-lim, lim)
            z[i] = z[i].coerceIn(-lim, lim)
            val ivx = (x[i] - ox) / dt
            val ivz = (z[i] - oz) / dt
            holdVX[i] += (ivx - holdVX[i]) * min(1f, dt * 25f)
            holdVZ[i] += (ivz - holdVZ[i]) * min(1f, dt * 25f)
            vx[i] = holdVX[i]
            vz[i] = holdVZ[i]
            w[i] = holdW[i]
        }

        // Atrito da mesa e movimento dos corpos livres.
        val damp = exp(-FRICTION * dt)
        val wdamp = exp(-SPIN_FRICTION * dt)
        for (i in 0..1) {
            if (heldBy[i] >= 0) continue
            vx[i] *= damp
            vz[i] *= damp
            w[i] *= wdamp
            val sp = hypot(vx[i], vz[i])
            if (sp > MAX_SPEED) {
                vx[i] *= MAX_SPEED / sp
                vz[i] *= MAX_SPEED / sp
            }
            if (sp < STOP_SPEED) { vx[i] = 0f; vz[i] = 0f }
            if (abs(w[i]) < STOP_SPIN) w[i] = 0f
            x[i] += vx[i] * dt
            z[i] += vz[i] * dt
            ang[i] = wrapAngle(ang[i] + w[i] * dt)
        }

        for (it in 0 until 2) {
            for (i in 0..1) wallCollide(i)
            bodyCollide()
            for (c in 0 until hcN) {
                for (i in 0..1) {
                    if (heldBy[i] >= 0 && heldBy[i] == hcOwner[c]) continue    // a mão que segura não empurra o que segura
                    handCollide(c, i)
                }
            }
            for (i in 0..1) wallCollide(i)
        }
    }

    // ---------- contatos ----------

    /** Deixa o corpo i fora das bordas da mesa. */
    private fun wallCollide(i: Int) {
        if (heldBy[i] >= 0) return
        if (i == 1) {
            val r = size[1]
            val lim = TABLE_HALF - r
            if (x[1] < -lim) { x[1] = -lim; wallImpulse(1, 1f, 0f, -lim, z[1]) }
            if (x[1] > lim) { x[1] = lim; wallImpulse(1, -1f, 0f, lim, z[1]) }
            if (z[1] < -lim) { z[1] = -lim; wallImpulse(1, 0f, 1f, x[1], -lim) }
            if (z[1] > lim) { z[1] = lim; wallImpulse(1, 0f, -1f, x[1], lim) }
            return
        }
        // Quadrado: vê os 4 cantos contra cada borda.
        val c = cos(ang[0])
        val s = sin(ang[0])
        val h = size[0]
        for (k in 0 until 4) {
            val lx = if (k == 0 || k == 3) -h else h
            val lz = if (k < 2) -h else h
            val px = x[0] + lx * c - lz * s
            val pz = z[0] + lx * s + lz * c
            if (px < -TABLE_HALF) { x[0] += -TABLE_HALF - px; wallImpulse(0, 1f, 0f, px, pz) }
            if (px > TABLE_HALF) { x[0] -= px - TABLE_HALF; wallImpulse(0, -1f, 0f, px, pz) }
            if (pz < -TABLE_HALF) { z[0] += -TABLE_HALF - pz; wallImpulse(0, 0f, 1f, px, pz) }
            if (pz > TABLE_HALF) { z[0] -= pz - TABLE_HALF; wallImpulse(0, 0f, -1f, px, pz) }
        }
    }

    private fun wallImpulse(i: Int, nx: Float, nz: Float, px: Float, pz: Float) {
        // Para o disco o ponto de contato é o próprio centro (sem giro); para o quadrado é o canto.
        val rx = if (i == 1) 0f else px - x[i]
        val rz = if (i == 1) 0f else pz - z[i]
        impulse(i, -1, nx, nz, rx, rz, 0f, 0f, 0f, 0f, 0f, WALL_E)
    }

    /** Quadrado contra disco. */
    private fun bodyCollide() {
        // Contato disco -> quadrado: ponto mais perto do disco dentro do quadrado.
        if (!circleVsBox(x[1], z[1], size[1], 0)) return
        // cnX/cnZ apontam do quadrado para o disco; cpX/cpZ é o ponto no quadrado.
        val pen = cPen
        val nx = cnX
        val nz = cnZ
        val px = cpX
        val pz = cpZ
        val im0 = if (heldBy[0] >= 0) 0f else im[0]
        val im1 = if (heldBy[1] >= 0) 0f else im[1]
        val tot = im0 + im1
        if (tot <= 0f) return
        x[1] += nx * pen * (im1 / tot)
        z[1] += nz * pen * (im1 / tot)
        x[0] -= nx * pen * (im0 / tot)
        z[0] -= nz * pen * (im0 / tot)
        // Impulso: disco (A) contra quadrado (B), normal aponta do quadrado para o disco.
        val rAx = 0f
        val rAz = 0f
        val rBx = px - x[0]
        val rBz = pz - z[0]
        impulse(1, 0, nx, nz, rAx, rAz, rBx, rBz, 0f, 0f, 0f, BODY_E)
    }

    /**
     * Um círculo (cx, cz, r) toca o quadrado `bi`? Se sim, preenche cpX/cpZ (ponto do quadrado mais perto do círculo),
     * cnX/cnZ (normal, do quadrado para o círculo) e cPen (quanto entrou). Só serve para o quadrado (bi = 0).
     */
    private fun circleVsBox(cx: Float, cz: Float, r: Float, bi: Int): Boolean {
        val c = cos(ang[bi])
        val s = sin(ang[bi])
        val dx = cx - x[bi]
        val dz = cz - z[bi]
        // Para o referencial do quadrado.
        val lx = dx * c + dz * s
        val lz = -dx * s + dz * c
        val h = size[bi]
        val qx = lx.coerceIn(-h, h)
        val qz = lz.coerceIn(-h, h)
        val ddx = lx - qx
        val ddz = lz - qz
        val dist = sqrt(ddx * ddx + ddz * ddz)
        val nlx: Float
        val nlz: Float
        val pen: Float
        var pqx = qx
        var pqz = qz
        if (dist > 1e-6f) {
            if (dist >= r) return false
            nlx = ddx / dist
            nlz = ddz / dist
            pen = r - dist
        } else {
            // O centro está dentro do quadrado: sai pela face mais perto.
            val ex = h - abs(lx)
            val ez = h - abs(lz)
            if (ex < ez) {
                nlx = if (lx >= 0f) 1f else -1f
                nlz = 0f
                pqx = nlx * h
                pqz = lz
                pen = ex + r
            } else {
                nlx = 0f
                nlz = if (lz >= 0f) 1f else -1f
                pqx = lx
                pqz = nlz * h
                pen = ez + r
            }
        }
        // De volta ao mundo.
        cnX = nlx * c - nlz * s
        cnZ = nlx * s + nlz * c
        cpX = x[bi] + pqx * c - pqz * s
        cpZ = z[bi] + pqx * s + pqz * c
        cPen = pen
        return true
    }

    /** Colizor da mão c contra o corpo i (a mão não tem massa: só empurra). */
    private fun handCollide(c: Int, i: Int) {
        val hr = hcR[c]
        if (i == 1) {
            val dx = x[1] - hcX[c]
            val dz = z[1] - hcZ[c]
            val d = hypot(dx, dz)
            val rr = size[1] + hr
            if (d >= rr) return
            val nx: Float
            val nz: Float
            if (d > 1e-6f) { nx = dx / d; nz = dz / d } else { nx = 1f; nz = 0f }
            val pen = rr - d
            if (heldBy[1] < 0) {
                x[1] += nx * pen
                z[1] += nz * pen
            }
            impulse(1, -1, nx, nz, 0f, 0f, 0f, 0f, hcVX[c], hcVZ[c], 0f, HAND_E)
        } else {
            if (!circleVsBox(hcX[c], hcZ[c], hr, 0)) return
            // Normal do quadrado para a mão; o quadrado é empurrado para o lado contrário.
            val nx = -cnX
            val nz = -cnZ
            if (heldBy[0] < 0) {
                x[0] += nx * cPen
                z[0] += nz * cPen
            }
            val rx = cpX - x[0]
            val rz = cpZ - z[0]
            impulse(0, -1, nx, nz, rx, rz, 0f, 0f, hcVX[c], hcVZ[c], 0f, HAND_E)
        }
    }

    /**
     * Impulso no corpo a (e, se b >= 0, também no b). A normal (nx, nz) aponta para o corpo a, vinda do outro.
     * (rax, raz) = do centro de a ao ponto de contato; o mesmo para b (rbx, rbz). vox, voz = velocidade de quem
     * empurra (a mão ou a parede), usada quando b < 0.
     */
    private fun impulse(
        a: Int, b: Int, nx: Float, nz: Float,
        rax: Float, raz: Float, rbx: Float, rbz: Float,
        vox: Float, voz: Float, unused: Float, e: Float
    ) {
        val ima = if (heldBy[a] >= 0) 0f else im[a]
        val iia = if (heldBy[a] >= 0) 0f else ii[a]
        // Velocidade do ponto de contato em a.
        val vax = vx[a] - w[a] * raz
        val vaz = vz[a] + w[a] * rax
        var vbx = vox
        var vbz = voz
        var imb = 0f
        var iib = 0f
        if (b >= 0) {
            imb = if (heldBy[b] >= 0) 0f else im[b]
            iib = if (heldBy[b] >= 0) 0f else ii[b]
            vbx = vx[b] - w[b] * rbz
            vbz = vz[b] + w[b] * rbx
        }
        val rvx = vax - vbx
        val rvz = vaz - vbz
        val vn = rvx * nx + rvz * nz
        if (vn >= 0f) return                       // já estão se afastando
        val crA = rax * nz - raz * nx
        val crB = rbx * nz - rbz * nx
        val den = ima + imb + crA * crA * iia + crB * crB * iib
        if (den <= 1e-9f) return
        val j = -(1f + e) * vn / den
        applyImpulse(a, nx * j, nz * j, rax, raz, ima, iia)
        if (b >= 0) applyImpulse(b, -nx * j, -nz * j, rbx, rbz, imb, iib)
        // Atrito no contato (freia o deslizar de lado e dá giro).
        val tx = -nz
        val tz = nx
        val rvx2 = (vx[a] - w[a] * raz) - (if (b >= 0) vx[b] - w[b] * rbz else vox)
        val rvz2 = (vz[a] + w[a] * rax) - (if (b >= 0) vz[b] + w[b] * rbx else voz)
        val vt = rvx2 * tx + rvz2 * tz
        val crAt = rax * tz - raz * tx
        val crBt = rbx * tz - rbz * tx
        val dent = ima + imb + crAt * crAt * iia + crBt * crBt * iib
        if (dent <= 1e-9f) return
        var jt = -vt / dent
        val lim = CONTACT_MU * j
        jt = jt.coerceIn(-lim, lim)
        applyImpulse(a, tx * jt, tz * jt, rax, raz, ima, iia)
        if (b >= 0) applyImpulse(b, -tx * jt, -tz * jt, rbx, rbz, imb, iib)
    }

    private fun applyImpulse(i: Int, jx: Float, jz: Float, rx: Float, rz: Float, imi: Float, iii: Float) {
        if (imi <= 0f && iii <= 0f) return
        vx[i] += jx * imi
        vz[i] += jz * imi
        w[i] += (rx * jz - rz * jx) * iii
    }

    companion object {
        const val TABLE_HALF = 0.5f
        const val SQ_HALF = 0.10f
        const val DISC_R = 0.11f
        const val SQ_MASS = 1.0f
        const val DISC_MASS = 0.8f
        const val HC_MAX = 160
        const val FRICTION = 2.4f          // atrito com a mesa (maior = para mais rápido)
        const val SPIN_FRICTION = 3.0f     // atrito do giro
        const val STOP_SPEED = 0.01f
        const val STOP_SPIN = 0.05f
        const val MAX_SPEED = 3.5f         // velocidade máxima (mesa por segundo)
        const val MAX_SPIN = 14f
        const val WALL_E = 0.35f           // quique na borda da mesa
        const val BODY_E = 0.45f           // quique do quadrado contra o disco
        const val HAND_E = 0.12f           // quique na mão (baixo: a mão "empurra" mais do que "bate")
        const val CONTACT_MU = 0.35f       // atrito nos contatos
        const val HOLD_FOLLOW = 28f        // quão rápido o corpo segurado acompanha a mão

        fun wrapAngle(a: Float): Float {
            var r = a
            while (r > 3.1415927f) r -= 6.2831855f
            while (r < -3.1415927f) r += 6.2831855f
            return r
        }
    }
}
