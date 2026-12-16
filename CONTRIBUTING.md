# Manutenção do CastControl

Guia rápido para quem for mexer no código (pessoa ou IA).

## Regras que não mudam

- **Pacote `com.bruno.controletv`, preferências `controle_tv` e
  chave de assinatura são permanentes.** Mudar qualquer um quebra
  instalar por cima e apaga pareamento/dados de quem já usa.
- **Nunca publique** `android/debug.keystore`, tokens, chaves de
  API nem dados de rede reais (IPs/MACs) — nem em teste, nem em
  exemplo de documentação. Use valores fictícios.
- **Sem contornar DRM nem propaganda**: streaming toca pelo
  aplicativo oficial; anúncio só pelos comandos oficiais do Cast.
  Nada de download/cópia de vídeo do YouTube, seek por cima de
  anúncio ou automação por acessibilidade.
- **Nenhum I/O de rede na thread da UI** e handlers blindados:
  exceção vira mensagem + diagnóstico, nunca fecha o aplicativo.
- Diagnóstico nunca registra token, chave TMDB nem ids de sessão.

## Como adicionar uma função

1. Lógica pura primeiro, no pacote do assunto, com Javadoc na
   classe pública e testes em `android/tests/TestMain.java`.
2. Tela/entrada na `MainActivity` respeitando o modo simples vs.
   configurações avançadas e a visibilidade contextual
   (`domain/Settings`): sem aparelho/sessão, o cartão não aparece.
3. Confira o mapa em `FEATURES.md`: cada função tem um lugar
   canônico; atualize a tabela ao mover/criar função.
4. Teste no aparelho real quando envolver TV/Chromecast: o
   diagnóstico do aplicativo é a fonte da verdade. Descreva a
   função como "implementada, aguardando teste" até confirmar.

## Entregar uma versão

1. Suba `versionName`/`versionCode` no `AndroidManifest.xml` e em
   `domain/AppVersion.java` (+ entrada no changelog do app).
2. Rode todos os testes JVM e o `android/build.sh`; confira
   `apksigner verify` e o `aapt2 dump badging`.
3. Preserve o APK como `controle-tv-bruno-vX.Y.Z.apk` fora do
   repositório (APK não vai para o git; vai para a Release).
4. Linha nova em `VERSIONS.md` (bytes + SHA-256) e seção da versão
   no histórico do README/CHANGELOG quando aplicável.
5. Gere o manifesto com `tools/publish-update.py`, crie a Release
   `vX.Y.Z` no GitHub anexando `controle-tv-bruno.apk` e faça commit
   do `update.json` na `main` (passo a passo em `UPDATE.md`).

## Refatoração

A `MainActivity` concentra as telas; a direção é extrair
responsabilidades coesas (formatação, textos de diagnóstico,
controladores de seção) para classes próprias sem mudar
comportamento, sempre com os testes verdes antes/depois. O plano
restante fica registrado em `ARCHITECTURE.md`.
