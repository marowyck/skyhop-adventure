# SkyHop Adventure

Jogo de plataforma 2D para Android, feito em **Kotlin + XML**. O mundo reage ao lugar onde o jogador está: o GPS encontra a cidade, a internet traz o clima de agora, e o cenário e a física mudam junto.

Tema escolhido: **Mini Platform Adventure**.

![Menu com o clima real da cidade](docs/screenshots/menu-clima-real.png)

## O jogo

Corra, pule, colete moedas, desvie dos inimigos e chegue à bandeira antes de o tempo acabar.

| Fase | Nome | Dificuldade | Novidades | Tempo |
|---|---|---|---|---|
| 1 | Campos Verdes | Fácil | Buracos curtos e primeiros inimigos | 150 s |
| 2 | Cavernas de Cristal | Médio | Elevadores, espinhos e inimigos voadores | 170 s |
| 3 | Castelo nas Nuvens | Difícil | Pontes que desmoronam, vãos maiores e inimigos mais rápidos | 200 s |

- **Vidas:** começa com 3, e os corações aumentam até 5.
- **Pontuação:** moeda 100, inimigo derrotado 200, checkpoint 150. Ao concluir, soma 10 por segundo restante e 500 por vida.
- **Estrelas:** 1 por concluir, 2 com metade das moedas, 3 com 80% das moedas e no máximo uma vida perdida.
- **Progresso:** cada fase libera a seguinte. As moedas juntadas desbloqueiam trajes.
- **Controle preciso:** pulo com altura variável, tolerância na beirada (*coyote time*) e pulo antecipado (*buffer*).

| Fase 1 | Fase 2 |
|---|---|
| ![Campos Verdes](docs/screenshots/fase1-campos.png) | ![Cavernas de Cristal](docs/screenshots/fase2-cavernas.png) |
| **Fase 3** | **Seleção de fases** |
| ![Castelo nas Nuvens](docs/screenshots/fase3-castelo.png) | ![Seleção de fases](docs/screenshots/fases.png) |

## O que há de inteligente

- **Clima vivo:** chuva, neve e tempestade deixam o piso escorregadio; vento a partir de 15 km/h empurra o herói no ar; a noite traz estrelas e vaga-lumes; o calor doura a paisagem.
- **Ajuda na hora certa:** depois de 2 vidas perdidas no mesmo trecho, o jogo oferece um escudo.
- **Simular clima:** em *Ajustes* dá para escolher sol, calorão, noite, chuva, tempestade ou neve, útil para a apresentação.
- **Nada trava o jogo:** sem permissão, sensor ou internet, continuam valendo os botões na tela e o último clima conhecido (ou o padrão).

| Céu limpo (simulado) | Tempestade (simulada) |
|---|---|
| ![Menu ensolarado](docs/screenshots/menu-sol.png) | ![Fase sob tempestade](docs/screenshots/tempestade.png) |

## Recursos do aparelho

Os arquivos abaixo ficam em `app/src/main/java/com/skyhop/adventure/`.

| Recurso | Como aparece no jogo | Onde está no código |
|---|---|---|
| **Giroscópio** | Profundidade no cenário ao mover o aparelho; giro rápido dá um *dash* | `device/MotionSensors.kt` |
| **Sensor de gravidade** | Opção de andar inclinando o aparelho | `device/MotionSensors.kt` |
| **Câmera** | A selfie vira o rosto do herói, no jogo e no ranking | `ui/HeroActivity.kt`, `device/AvatarStore.kt` |
| **Microfone** | Gritar ou soprar ativa o **Super Pulo** | `device/MicMeter.kt`, `device/ShoutDetector.kt` |
| **GPS** | Localiza o jogador; a cidade aparece no menu e no ranking | `device/LocationProvider.kt` |
| **Internet** | Clima atual pela API Open-Meteo | `data/weather/WeatherRepository.kt` |
| **Vibração e som** | Retorno em pulo, moeda, dano e vitória | `device/Feedback.kt`, `device/SoundSynth.kt` |

### Privacidade

A selfie e o ranking ficam só no aparelho. O áudio do microfone é usado apenas para medir o volume e não é gravado. Para consultar o clima, o app envia à Open-Meteo as coordenadas arredondadas em duas casas decimais (cerca de 1 km). O nome da cidade vem do `Geocoder` do Android, que consulta o serviço de localização do sistema.

## Recursos de programação Android

| Recurso | Onde |
|---|---|
| Activities e Intents | `ui/` |
| Layouts XML e ViewBinding | `app/src/main/res/layout/` |
| RecyclerView | `ui/LevelsActivity.kt`, `ui/RankingActivity.kt` |
| Permissões em tempo de execução | `ui/MainActivity.kt`, `ui/GameActivity.kt`, `ui/SettingsActivity.kt` |
| Banco de dados Room (ranking e progresso) | `data/db/AppDatabase.kt` |
| SharedPreferences (ajustes) | `data/Settings.kt` |
| Retrofit (API REST) | `data/weather/WeatherRepository.kt` |
| Corrotinas | clima, GPS, banco de dados e foto |
| SurfaceView e Canvas (motor gráfico próprio) | `game/view/` |
| FileProvider | `AndroidManifest.xml`, `res/xml/file_paths.xml` |

| Meu Herói | Ranking |
|---|---|
| ![Meu Herói](docs/screenshots/meu-heroi.png) | ![Ranking com selfie, cidade e clima](docs/screenshots/ranking.png) |
| **Ajustes** | |
| ![Ajustes](docs/screenshots/ajustes.png) | |

*As capturas são do emulador. A foto do ranking vem da câmera virtual, e a partida registrada ali foi feita num mapa reduzido de teste.*

## Como rodar

### Pelo Android Studio

1. Abra a pasta do projeto (`File > Open`) e aguarde a sincronização do Gradle.
2. Em *Device Manager*, crie um emulador com imagem **Google APIs** (necessária para a localização) e câmera frontal *Emulated* ou *Webcam*.
3. Clique em **Run**.

### Pelo terminal

É preciso ter o JDK 17 ou mais novo e o Android SDK.

```bash
./gradlew assembleDebug        # gera app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug         # instala no emulador ou aparelho conectado
./gradlew testDebugUnitTest    # testes
./gradlew lintDebug            # análise estática
```

No Windows, use `gradlew.bat` no lugar de `./gradlew`.

### Testando os sensores no emulador

| Recurso | Como simular |
|---|---|
| GPS | *Extended controls > Location*, ou `adb emu geo fix <longitude> <latitude>`; depois toque em **Atualizar clima** |
| Giroscópio e inclinação | *Extended controls > Virtual sensors* e gire o aparelho |
| Câmera | A câmera virtual funciona sozinha; com *Webcam*, usa a do computador |
| Microfone | Ligue *Extended controls > Microphone > Virtual microphone uses host audio input*, ou `adb emu avd hostmicon` |

### Controles

| Ação | Na tela | Teclado | Pelo aparelho |
|---|---|---|---|
| Andar | ◀ ▶ | setas ou A / D | inclinar (opcional) |
| Pular | ▲ (segure para ir mais alto) | espaço, W ou seta para cima | |
| Dash | » | X ou Shift esquerdo | giro rápido |
| Super Pulo | botão (quando o microfone está desligado) | C | gritar ou soprar |

## Organização do código

```
app/src/main/
├── assets/levels/     fases em arquivos de texto
├── java/com/skyhop/adventure/
│   ├── game/engine/   física, colisões, entidades e pontuação (Kotlin puro)
│   ├── game/view/     loop do jogo e desenho em Canvas
│   ├── game/          clima do mundo
│   ├── device/        sensores, câmera, microfone, GPS, som e vibração
│   ├── data/          Room, SharedPreferences, Retrofit e leitura das fases
│   └── ui/            uma Activity por tela
└── res/               layouts, cores, temas, fontes e desenhos
```

### Criando uma fase

Cada fase é um arquivo com um cabeçalho (`nome`, `tema`, `tempo`, `inimigos`), uma linha `---` e o mapa desenhado com símbolos:

| Símbolo | Significado | Símbolo | Significado |
|---|---|---|---|
| `#` | chão | `o` | moeda |
| `=` | tijolo | `H` | vida extra |
| `-` | plataforma atravessável | `C` | checkpoint |
| `^` | espinho | `E` | inimigo terrestre |
| `S` | mola | `V` | inimigo voador |
| `F` | chegada | `M` / `U` | plataforma móvel horizontal / vertical |
| `P` | início | `X` | bloco que desmorona |
| `.` | vazio | | |

## Testes

São 24 testes unitários: física e colisões, pontuação, vidas e escudo, conversão do clima, detector de grito e um **verificador de fases**, que usa a física real do jogo para procurar um caminho até a chegada em cada uma das três fases, inclusive com chuva e vento.

## Créditos

- Dados de clima: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).
- Fonte [Lilita One](https://fonts.google.com/specimen/Lilita+One), licença OFL (`licenses/LilitaOne-OFL.txt`).
- Personagens, cenários, ícone e efeitos sonoros são originais, gerados pelo próprio projeto.
