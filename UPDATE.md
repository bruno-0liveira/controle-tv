# Atualização automática do CastControl

O aplicativo verifica um manifesto `update.json` (somente HTTPS),
baixa o APK novo com progresso, confere **SHA-256, pacote, versão e
assinatura** e abre o instalador oficial do Android. Como toda
versão é assinada com a **mesma chave**, instala por cima e preserva
pareamento, aparelhos, histórico, fila, favoritos e perfil.
**Não desinstale o aplicativo atual.**

## Fonte oficial

- Repositório: `bruno-0liveira/controle-tv` (público)
- Manifesto:
  `https://raw.githubusercontent.com/bruno-0liveira/controle-tv/main/update.json`
- APK de cada versão:
  `https://github.com/bruno-0liveira/controle-tv/releases/download/v<versão>/controle-tv-bruno.apk`

O nome do arquivo do APK continua `controle-tv-bruno.apk` mesmo após
a renomeação para CastControl (v3.6.0): é o padrão que as versões já
instaladas montam a partir de usuário/repositório, então trocá-lo
quebraria a atualização de quem já configurou a fonte.

No celular: **Configurações → Configurações avançadas → Fonte de
atualização**, usuário `bruno-0liveira`, repositório `controle-tv`,
**Usar este GitHub**. Na primeira atualização o Android pede a
permissão "Permitir desta fonte" para o CastControl; ative e volte —
o aplicativo continua a instalação sozinho.

## Publicar uma versão nova

1. Gere o APK e rode os testes (ver `CONTRIBUTING.md`).
2. Gere o manifesto a partir do APK final:
   ```bash
   python3 tools/publish-update.py controle-tv-bruno.apk \
       --user bruno-0liveira --repo controle-tv \
       --notes "Novidades desta versão"
   ```
3. No GitHub, crie uma **Release** com a tag `v<versão>`
   (ex.: `v3.6.0`) e anexe o arquivo `controle-tv-bruno.apk`.
   (A integração do Muse com o GitHub não cria Release nem anexa
   binário: esse passo é manual, uma vez por versão.)
4. Faça commit do `update.json` novo na branch `main`, junto com o
   código e a documentação da versão.
5. Ao abrir o aplicativo (no máximo a cada 12 horas) ou em
   **Configurações → Atualizações → Verificar agora**, a nova versão
   aparece com as novidades. **Atualizar agora** baixa, confere e
   instala; **Depois** lembra de novo em 24 horas.

⚠️ **Nunca publique a chave de assinatura** (`android/debug.keystore`):
quem a tiver assina um APK falso que instala por cima do verdadeiro
e herda dados/permissões. O `.gitignore` bloqueia `*.keystore` e
`*.apk`. Guarde uma cópia cifrada da chave fora do repositório —
perder a chave significa nunca mais atualizar por cima.

## Formato do manifesto

```json
{
  "versionCode": 27,
  "versionName": "3.6.0",
  "apkUrl": "https://github.com/bruno-0liveira/controle-tv/releases/download/v3.6.0/controle-tv-bruno.apk",
  "sha256": "<64 caracteres hexadecimais do APK>",
  "sizeBytes": 0,
  "notes": "Novidades desta versão",
  "minVersionCode": 0
}
```

- `minVersionCode` é opcional: se a versão instalada for menor, o
  aplicativo avisa que precisa passar por uma intermediária antes.
- Segurança: só HTTPS (inclusive redirecionamentos), SHA-256
  obrigatório, sem downgrade, teto de tamanho, e o diagnóstico
  nunca registra endereços com token.
