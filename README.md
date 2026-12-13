# Ceu - Gerenciador de arquivos (Android nativo)

App nativo em Kotlin + Jetpack Compose. É a versão Android do seu gerenciador em HTML.

## Como gerar o APK pelo GitHub

1. Crie um repositório novo no GitHub.
2. Envie todo o conteúdo desta pasta, incluindo a pasta oculta `.github`.
   - Pelo site: "Add file > Upload files". Arraste os arquivos e pastas.
   - Se o navegador não enviar a pasta `.github`, crie o arquivo `.github/workflows/build.yml` pelo site e cole o conteúdo do arquivo de mesmo nome.
3. Abra a aba **Actions**. O build "Gerar APK" começa sozinho. Se não começar, clique em "Gerar APK > Run workflow".
4. Quando terminar (uns 5 a 8 minutos), abra a execução e baixe **Ceu-APK** em "Artifacts".
5. Descompacte o zip e instale o `app-release.apk` no celular. Será preciso permitir "instalar apps desconhecidos".

## Primeiro uso

- Ao abrir, toque em **Permitir acesso** e ative "Acesso a todos os arquivos". É isso que permite ver o celular e o cartão de memória.
- Toque em **Selecionar pasta**. Escolha "Armazenamento interno", "Cartão de memória" ou uma pasta rápida. Para outra pasta, use "Escolher outra pasta…".
- A última pasta aberta é reaberta sozinha da próxima vez.

## O que tem

- Arquivos: pastas que abrem e fecham, miniaturas, busca, selecionar vários (segure um item), copiar, recortar, colar, excluir, renomear, nova pasta e novo arquivo.
- Mídia: fotos, vídeos e músicas em tela cheia, deslizando para cima ou para baixo. Músicas continuam com a tela desligada e têm controles na notificação.
- Texto: editor com quebra de linha, salvar e narração em voz alta (português do Brasil).
- PDF e páginas HTML abrem dentro do app. Outros tipos abrem com o app padrão do Android.
- Notas: guardadas no aparelho, com importar e baixar cópia.
- App: lista dos artigos do blog aplicativoibs.blogspot.com, que abrem em tela cheia.
- Configurações: repetir ou próximo, reproduzir ao abrir, quebra de linha, velocidade da narração.
