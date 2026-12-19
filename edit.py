#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""VzTune: targeted English comment updates. Dry-run by default."""
import argparse
import datetime
import hashlib
import json
import os
from pathlib import Path
import re
import stat
import sys
import tempfile

ROOT = Path('/storage/emulated/0/VzTune_insurance/VzTune')
BACKUP = Path('/storage/emulated/0/VzTune_insurance/backup')
WORKFLOW = '.github/workflows/build.yml'
WORKFLOW_SIGNATURE = '49da5dfaeff873002367d20c196c72e1fcbcd4313339513749929ef5a3e9a957'
RULES = {'.github/workflows/build.yml': {'# ---------- 3. Gradle + cache automático ----------': '# ---------- 3. Gradle and automatic '
                                                                                         'caching ----------',
                                 '# ---------- 4. Permissão do wrapper ----------': '# ---------- 4. Make the wrapper executable '
                                                                                    '----------',
                                 '# ---------- 6. Testes unitários ----------': '# ---------- 6. Unit tests ----------',
                                 '# ---------- 7. Build debug (só em push/PR, não em tag) ----------': '# ---------- 7. Debug '
                                                                                                       'build for branch pushes '
                                                                                                       'and pull requests '
                                                                                                       '----------',
                                 '# ---------- 8. Upload do relatório de lint (sempre) ----------': '# ---------- 8. Always '
                                                                                                    'upload the lint report '
                                                                                                    '----------',
                                 '# Cache de leitura em PRs para não poluir o cache do main': '# Make the cache read-only for '
                                                                                              'pull requests.',
                                 '# Cancela builds antigos do mesmo branch/tag': '# Cancel older runs for the same branch or '
                                                                                 'tag.',
                                 '# RELEASE — só roda quando a ref é uma tag v*.*.*': '# Release steps run only for version '
                                                                                      'tags.'},
 'app/build.gradle.kts': {'// Media3 (tela Shorts - :data usa implementation, nao expoe pro :app)': '// Media3 for Shorts: :data '
                                                                                                    'declares it as an '
                                                                                                    'implementation dependency, '
                                                                                                    'so :app needs its own '
                                                                                                    'dependency.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/ProfileOptionsSheet.kt': {'// Legado: nao usados mais. Mantidos pra nao quebrar quem ainda passa eles.': '// '
                                                                                                                                                                          '1. '
                                                                                                                                                                          'Save '
                                                                                                                                                                          'to '
                                                                                                                                                                          'the '
                                                                                                                                                                          'library.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/TrackMenuViewModel.kt': {'// Foto do artista/canal da linha "Ir para a pagina do artista/canal" do menu.': '// '
                                                                                                                                                                            '5. '
                                                                                                                                                                            'Open '
                                                                                                                                                                            'the '
                                                                                                                                                                            'channel '
                                                                                                                                                                            'or '
                                                                                                                                                                            'artist '
                                                                                                                                                                            'page.',
                                                                                          "// InnerTube player com cliente YTMUSIC devolve a MUSICA do video (ex: video do canal 'th' com musica do artista 'TH' -> UC do TH), nao quem postou. Sem canal NewPipe = nao navega.": '// '
                                                                                                                                                                                                                                                                                  'Artist '
                                                                                                                                                                                                                                                                                  'or '
                                                                                                                                                                                                                                                                                  'channel '
                                                                                                                                                                                                                                                                                  'image '
                                                                                                                                                                                                                                                                                  'for '
                                                                                                                                                                                                                                                                                  'the '
                                                                                                                                                                                                                                                                                  'menu '
                                                                                                                                                                                                                                                                                  'item '
                                                                                                                                                                                                                                                                                  'that '
                                                                                                                                                                                                                                                                                  'opens '
                                                                                                                                                                                                                                                                                  'its '
                                                                                                                                                                                                                                                                                  'page.',
                                                                                          '// nao quem postou (video do gamer Jazzghost com musica "Jazzghost"': '// '
                                                                                                                                                                 'Legacy '
                                                                                                                                                                 'parameters '
                                                                                                                                                                 'retained '
                                                                                                                                                                 'for '
                                                                                                                                                                 'callers '
                                                                                                                                                                 'that '
                                                                                                                                                                 'still '
                                                                                                                                                                 'supply '
                                                                                                                                                                 'them.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/sheets/TrackOptionsSheet.kt': {'// 1. Baixar (somente playlist local / recentemente tocadas: vira primeiro da lista)': '// '
                                                                                                                                                                                 '1. '
                                                                                                                                                                                 'Download '
                                                                                                                                                                                 'comes '
                                                                                                                                                                                 'first '
                                                                                                                                                                                 'only '
                                                                                                                                                                                 'for '
                                                                                                                                                                                 'local '
                                                                                                                                                                                 'playlists '
                                                                                                                                                                                 'and '
                                                                                                                                                                                 'recently '
                                                                                                                                                                                 'played '
                                                                                                                                                                                 'items.',
                                                                                         '// 6. Ir para o album': '// 6. Open '
                                                                                                                  'the album.',
                                                                                         '// 7. Ir para a pagina do artista/canal (1 artista / varios artistas / video = canal)': '// '
                                                                                                                                                                                  '7. '
                                                                                                                                                                                  'Open '
                                                                                                                                                                                  'the '
                                                                                                                                                                                  'artist '
                                                                                                                                                                                  'or '
                                                                                                                                                                                  'channel '
                                                                                                                                                                                  'page, '
                                                                                                                                                                                  'depending '
                                                                                                                                                                                  'on '
                                                                                                                                                                                  'the '
                                                                                                                                                                                  'media '
                                                                                                                                                                                  'and '
                                                                                                                                                                                  'its '
                                                                                                                                                                                  'credits.',
                                                                                         '// 8. Mostrar creditos (somente musica ou video clipe da musica)': '// '
                                                                                                                                                             '8. '
                                                                                                                                                             'Show '
                                                                                                                                                             'credits '
                                                                                                                                                             'only '
                                                                                                                                                             'for '
                                                                                                                                                             'songs '
                                                                                                                                                             'and '
                                                                                                                                                             'music '
                                                                                                                                                             'videos.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/AccountCacheStore.kt': {'// Salva: curtidos YT + Music, inscritos, comentarios, playlists, publicados, tags, lastSync.': '// '
                                                                                                                                                                                        'Cache '
                                                                                                                                                                                        'YouTube '
                                                                                                                                                                                        'and '
                                                                                                                                                                                        'Music '
                                                                                                                                                                                        'likes, '
                                                                                                                                                                                        'subscriptions, '
                                                                                                                                                                                        'comments, '
                                                                                                                                                                                        'playlists, '
                                                                                                                                                                                        'published '
                                                                                                                                                                                        'items, '
                                                                                                                                                                                        'tags, '
                                                                                                                                                                                        'and '
                                                                                                                                                                                        'the '
                                                                                                                                                                                        'last '
                                                                                                                                                                                        'sync '
                                                                                                                                                                                        'time.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/AccountRepo.kt': {'// A regra de 3 min mora dentro do syncIfNeeded, aqui nao tem timer.': '// '
                                                                                                                                                         'syncIfNeeded '
                                                                                                                                                         'enforces '
                                                                                                                                                         'the '
                                                                                                                                                         'three-minute '
                                                                                                                                                         'interval; '
                                                                                                                                                         'this '
                                                                                                                                                         'caller '
                                                                                                                                                         'does '
                                                                                                                                                         'not '
                                                                                                                                                         'start '
                                                                                                                                                         'a '
                                                                                                                                                         'timer.',
                                                                                 '// Chama quando entrar no app (onResume) ou entrar numa pagina.': '// '
                                                                                                                                                    'Call '
                                                                                                                                                    'when '
                                                                                                                                                    'the '
                                                                                                                                                    'app '
                                                                                                                                                    'resumes '
                                                                                                                                                    'or '
                                                                                                                                                    'a '
                                                                                                                                                    'page '
                                                                                                                                                    'opens.',
                                                                                 '// Primeira entrada: syncIfNeeded respeita lastSync, nao busca a toa.': '// '
                                                                                                                                                          'On '
                                                                                                                                                          'first '
                                                                                                                                                          'entry, '
                                                                                                                                                          'syncIfNeeded '
                                                                                                                                                          'checks '
                                                                                                                                                          'the '
                                                                                                                                                          'last '
                                                                                                                                                          'sync '
                                                                                                                                                          'time '
                                                                                                                                                          'before '
                                                                                                                                                          'making '
                                                                                                                                                          'a '
                                                                                                                                                          'request.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/components/text/AccountRepository.kt': {'//   Se passou o intervalo, faz busca LEVE (assinatura) e so baixa o que mudou.': '//   '
                                                                                                                                                                          'After '
                                                                                                                                                                          'the '
                                                                                                                                                                          'interval, '
                                                                                                                                                                          'check '
                                                                                                                                                                          'a '
                                                                                                                                                                          'lightweight '
                                                                                                                                                                          'signature '
                                                                                                                                                                          'and '
                                                                                                                                                                          'fetch '
                                                                                                                                                                          'only '
                                                                                                                                                                          'changed '
                                                                                                                                                                          'data.',
                                                                                       '// - Sem polling de 10 em 10 min. Sem timer. Sem busca em segundo plano.': '// '
                                                                                                                                                                   '- '
                                                                                                                                                                   'No '
                                                                                                                                                                   'periodic '
                                                                                                                                                                   'timer, '
                                                                                                                                                                   'ten-minute '
                                                                                                                                                                   'polling, '
                                                                                                                                                                   'or '
                                                                                                                                                                   'background '
                                                                                                                                                                   'requests.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/artist/ArtistViewModel.kt': {'// FIX18 - Buscar mais: busca proxima pagina do UU e soma na mesma lista. Mais recentes / Em alta ganham mais itens. Mais antigos se atualiza sozinho porque ele e a mesma lista invertida, sem botao proprio.': '// '
                                                                                                                                                                                                                                                                                                      'Fetch '
                                                                                                                                                                                                                                                                                                      'the '
                                                                                                                                                                                                                                                                                                      'next '
                                                                                                                                                                                                                                                                                                      'uploads '
                                                                                                                                                                                                                                                                                                      'page '
                                                                                                                                                                                                                                                                                                      'and '
                                                                                                                                                                                                                                                                                                      'append '
                                                                                                                                                                                                                                                                                                      'it. '
                                                                                                                                                                                                                                                                                                      'Newest '
                                                                                                                                                                                                                                                                                                      'and '
                                                                                                                                                                                                                                                                                                      'popular '
                                                                                                                                                                                                                                                                                                      'sections '
                                                                                                                                                                                                                                                                                                      'gain '
                                                                                                                                                                                                                                                                                                      'items; '
                                                                                                                                                                                                                                                                                                      'the '
                                                                                                                                                                                                                                                                                                      'reversed '
                                                                                                                                                                                                                                                                                                      'oldest '
                                                                                                                                                                                                                                                                                                      'list '
                                                                                                                                                                                                                                                                                                      'updates '
                                                                                                                                                                                                                                                                                                      'automatically.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/medialist/MediaListHeader.kt': {'// Colapsado também fica Lupa, Favoritar, 3 pontinhos (quando tem favoritar)': '// '
                                                                                                                                                                       'Keep '
                                                                                                                                                                       'search, '
                                                                                                                                                                       'favorite '
                                                                                                                                                                       '(when '
                                                                                                                                                                       'available), '
                                                                                                                                                                       'and '
                                                                                                                                                                       'overflow '
                                                                                                                                                                       'actions '
                                                                                                                                                                       'visible '
                                                                                                                                                                       'in '
                                                                                                                                                                       'the '
                                                                                                                                                                       'collapsed '
                                                                                                                                                                       'header.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/medialist/MediaListScreen.kt': {'// Antes clicava e caía na busca por nome no YT Music, abrindo artista errado.': '// '
                                                                                                                                                                         'Avoid '
                                                                                                                                                                         'falling '
                                                                                                                                                                         'back '
                                                                                                                                                                         'to '
                                                                                                                                                                         'a '
                                                                                                                                                                         'name '
                                                                                                                                                                         'search '
                                                                                                                                                                         'that '
                                                                                                                                                                         'can '
                                                                                                                                                                         'open '
                                                                                                                                                                         'the '
                                                                                                                                                                         'wrong '
                                                                                                                                                                         'artist.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/medialist/MediaListViewModel.kt': {'// FIX SWIPE: arrastar = Adicionar a fila (final), nao PlayNext.': '// '
                                                                                                                                                              'Swiping '
                                                                                                                                                              'appends '
                                                                                                                                                              'the '
                                                                                                                                                              'item '
                                                                                                                                                              'to '
                                                                                                                                                              'the '
                                                                                                                                                              'queue '
                                                                                                                                                              'rather '
                                                                                                                                                              'than '
                                                                                                                                                              'playing '
                                                                                                                                                              'it '
                                                                                                                                                              'next.',
                                                                                          '// FIX8_OPEN_ARTIST - Se nao tem UC ainda, tenta resolver na hora em vez de desistir. Canal grande precisava disso.': '// '
                                                                                                                                                                                                                 'If '
                                                                                                                                                                                                                 'the '
                                                                                                                                                                                                                 'channel '
                                                                                                                                                                                                                 'ID '
                                                                                                                                                                                                                 'is '
                                                                                                                                                                                                                 'missing, '
                                                                                                                                                                                                                 'resolve '
                                                                                                                                                                                                                 'it '
                                                                                                                                                                                                                 'on '
                                                                                                                                                                                                                 'demand '
                                                                                                                                                                                                                 'before '
                                                                                                                                                                                                                 'navigating.',
                                                                                          '// Playlist do YouTube: NewPipe primeiro (faixas + canal real). Se vier vazia, cai pro InnerTube abaixo.': '// '
                                                                                                                                                                                                      'For '
                                                                                                                                                                                                      'YouTube '
                                                                                                                                                                                                      'playlists, '
                                                                                                                                                                                                      'try '
                                                                                                                                                                                                      'NewPipe '
                                                                                                                                                                                                      'first '
                                                                                                                                                                                                      'for '
                                                                                                                                                                                                      'tracks '
                                                                                                                                                                                                      'and '
                                                                                                                                                                                                      'owner '
                                                                                                                                                                                                      'information. '
                                                                                                                                                                                                      'Fall '
                                                                                                                                                                                                      'back '
                                                                                                                                                                                                      'to '
                                                                                                                                                                                                      'InnerTube '
                                                                                                                                                                                                      'if '
                                                                                                                                                                                                      'it '
                                                                                                                                                                                                      'returns '
                                                                                                                                                                                                      'no '
                                                                                                                                                                                                      'tracks.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/SearchViewModel.kt': {'// A aba ainda não foi pré-carregada: busca ela agora e, depois, pré-carrega': '// '
                                                                                                                                                                    'If '
                                                                                                                                                                    'this '
                                                                                                                                                                    'tab '
                                                                                                                                                                    'has '
                                                                                                                                                                    'not '
                                                                                                                                                                    'been '
                                                                                                                                                                    'loaded, '
                                                                                                                                                                    'fetch '
                                                                                                                                                                    'it '
                                                                                                                                                                    'now '
                                                                                                                                                                    'and '
                                                                                                                                                                    'then '
                                                                                                                                                                    'prefetch',
                                                                                    '// FIX19 - Sem fallback pro InnerTube: conteudo NewPipe fica SO no YouTube. Sem canal NewPipe = nao navega.': '// '
                                                                                                                                                                                                   'Keep '
                                                                                                                                                                                                   'NewPipe '
                                                                                                                                                                                                   'content '
                                                                                                                                                                                                   'on '
                                                                                                                                                                                                   'YouTube. '
                                                                                                                                                                                                   'Without '
                                                                                                                                                                                                   'a '
                                                                                                                                                                                                   'resolved '
                                                                                                                                                                                                   'channel, '
                                                                                                                                                                                                   'do '
                                                                                                                                                                                                   'not '
                                                                                                                                                                                                   'navigate '
                                                                                                                                                                                                   'or '
                                                                                                                                                                                                   'fall '
                                                                                                                                                                                                   'back '
                                                                                                                                                                                                   'to '
                                                                                                                                                                                                   'InnerTube.',
                                                                                    '// Mais parecido por Levenshtein, nunca mais o primeiro da busca': '// '
                                                                                                                                                        'Choose '
                                                                                                                                                        'the '
                                                                                                                                                        'closest '
                                                                                                                                                        'Levenshtein '
                                                                                                                                                        'match '
                                                                                                                                                        'instead '
                                                                                                                                                        'of '
                                                                                                                                                        'the '
                                                                                                                                                        'first '
                                                                                                                                                        'search '
                                                                                                                                                        'result.',
                                                                                    '// Query mudou no meio do prefetch? Para, a busca nova vai pré-carregar de novo.': '// '
                                                                                                                                                                        'Stop '
                                                                                                                                                                        'prefetching '
                                                                                                                                                                        'if '
                                                                                                                                                                        'the '
                                                                                                                                                                        'query '
                                                                                                                                                                        'changes; '
                                                                                                                                                                        'the '
                                                                                                                                                                        'new '
                                                                                                                                                                        'search '
                                                                                                                                                                        'starts '
                                                                                                                                                                        'its '
                                                                                                                                                                        'own '
                                                                                                                                                                        'prefetch.',
                                                                                    '// Rádio infinito: startRadio() faz a fila crescer sozinha quando está acabando.': '// '
                                                                                                                                                                        'Infinite '
                                                                                                                                                                        'radio: '
                                                                                                                                                                        'startRadio() '
                                                                                                                                                                        'extends '
                                                                                                                                                                        'the '
                                                                                                                                                                        'queue '
                                                                                                                                                                        'as '
                                                                                                                                                                        'it '
                                                                                                                                                                        'nears '
                                                                                                                                                                        'the '
                                                                                                                                                                        'end.',
                                                                                    '// Só mostra se a query/aba ainda for essa (prefetch ou troca de aba': '// '
                                                                                                                                                            'Display '
                                                                                                                                                            'results '
                                                                                                                                                            'only '
                                                                                                                                                            'if '
                                                                                                                                                            'the '
                                                                                                                                                            'query '
                                                                                                                                                            'and '
                                                                                                                                                            'tab '
                                                                                                                                                            'are '
                                                                                                                                                            'still '
                                                                                                                                                            'current;',
                                                                                    '// Usuário já digitou outra coisa? Não sobrescreve sugestões de outra query.': '// '
                                                                                                                                                                    'Do '
                                                                                                                                                                    'not '
                                                                                                                                                                    'replace '
                                                                                                                                                                    'suggestions '
                                                                                                                                                                    'if '
                                                                                                                                                                    'the '
                                                                                                                                                                    'user '
                                                                                                                                                                    'has '
                                                                                                                                                                    'already '
                                                                                                                                                                    'changed '
                                                                                                                                                                    'the '
                                                                                                                                                                    'query.',
                                                                                    '// Usuário trocou pra essa aba enquanto ela carregava: mostra na hora.': '// '
                                                                                                                                                              'If '
                                                                                                                                                              'the '
                                                                                                                                                              'user '
                                                                                                                                                              'opened '
                                                                                                                                                              'this '
                                                                                                                                                              'tab '
                                                                                                                                                              'while '
                                                                                                                                                              'it '
                                                                                                                                                              'was '
                                                                                                                                                              'loading, '
                                                                                                                                                              'display '
                                                                                                                                                              'the '
                                                                                                                                                              'results '
                                                                                                                                                              'immediately.',
                                                                                    '// channel == null -> nao navega. Nunca chuta artista por nome.': '// '
                                                                                                                                                       'If '
                                                                                                                                                       'the '
                                                                                                                                                       'channel '
                                                                                                                                                       'is '
                                                                                                                                                       'missing, '
                                                                                                                                                       'do '
                                                                                                                                                       'not '
                                                                                                                                                       'navigate '
                                                                                                                                                       'or '
                                                                                                                                                       'guess '
                                                                                                                                                       'an '
                                                                                                                                                       'artist '
                                                                                                                                                       'by '
                                                                                                                                                       'name.',
                                                                                    '// no meio da busca não pode sobrescrever a aba atual).': '// '
                                                                                                                                               'a '
                                                                                                                                               'stale '
                                                                                                                                               'prefetch '
                                                                                                                                               'or '
                                                                                                                                               'tab '
                                                                                                                                               'switch '
                                                                                                                                               'must '
                                                                                                                                               'not '
                                                                                                                                               'overwrite '
                                                                                                                                               'the '
                                                                                                                                               'active '
                                                                                                                                               'tab.',
                                                                                    '// o resto (o prefetch anterior é cancelado pra não duplicar a busca).': '// '
                                                                                                                                                              'the '
                                                                                                                                                              'remaining '
                                                                                                                                                              'tabs. '
                                                                                                                                                              'Cancel '
                                                                                                                                                              'the '
                                                                                                                                                              'earlier '
                                                                                                                                                              'prefetch '
                                                                                                                                                              'to '
                                                                                                                                                              'avoid '
                                                                                                                                                              'duplicate '
                                                                                                                                                              'requests.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/search/components/SearchResultCards.kt': {'// Tamanho igual a playlist: linha ja da 16dp esq / 8dp dir, entao o pai nao repete padding lateral.': '// '
                                                                                                                                                                                                         'The '
                                                                                                                                                                                                         'row '
                                                                                                                                                                                                         'already '
                                                                                                                                                                                                         'supplies '
                                                                                                                                                                                                         '16 '
                                                                                                                                                                                                         'dp '
                                                                                                                                                                                                         'start '
                                                                                                                                                                                                         'and '
                                                                                                                                                                                                         '8 '
                                                                                                                                                                                                         'dp '
                                                                                                                                                                                                         'end '
                                                                                                                                                                                                         'padding, '
                                                                                                                                                                                                         'so '
                                                                                                                                                                                                         'the '
                                                                                                                                                                                                         'parent '
                                                                                                                                                                                                         'adds '
                                                                                                                                                                                                         'none.',
                                                                                                 '// Unificacao: SwipeableRow, RowCard e VideoResultCard duplicados foram para components/rows e components/cards.': '// '
                                                                                                                                                                                                                     'Shared '
                                                                                                                                                                                                                     'row '
                                                                                                                                                                                                                     'and '
                                                                                                                                                                                                                     'card '
                                                                                                                                                                                                                     'implementations '
                                                                                                                                                                                                                     'live '
                                                                                                                                                                                                                     'in '
                                                                                                                                                                                                                     'components/rows '
                                                                                                                                                                                                                     'and '
                                                                                                                                                                                                                     'components/cards.',
                                                                                                 '// Video mantem 12dp do pai + VzVideoCard 0dp = 12dp, igual MediaList.': '// '
                                                                                                                                                                           'The '
                                                                                                                                                                           'parent '
                                                                                                                                                                           'supplies '
                                                                                                                                                                           'the '
                                                                                                                                                                           '12 '
                                                                                                                                                                           'dp '
                                                                                                                                                                           'inset; '
                                                                                                                                                                           'VzVideoCard '
                                                                                                                                                                           'adds '
                                                                                                                                                                           'no '
                                                                                                                                                                           'horizontal '
                                                                                                                                                                           'inset '
                                                                                                                                                                           'here.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsScreen.kt': {'// ANTES abria o Short no navegador quando logado. Agora o composer': '// '
                                                                                                                                                        'The '
                                                                                                                                                        'comment '
                                                                                                                                                        'composer '
                                                                                                                                                        'now '
                                                                                                                                                        'stays '
                                                                                                                                                        'inside '
                                                                                                                                                        'the '
                                                                                                                                                        'app;',
                                                                                 '// Abriu comentarios -> carrega reais via NewPipe, nao sample.': '// '
                                                                                                                                                   'Load '
                                                                                                                                                   'real '
                                                                                                                                                   'comments '
                                                                                                                                                   'through '
                                                                                                                                                   'NewPipe '
                                                                                                                                                   'when '
                                                                                                                                                   'the '
                                                                                                                                                   'comments '
                                                                                                                                                   'panel '
                                                                                                                                                   'opens.',
                                                                                 '// Barra de informacoes dos comentarios (curtir / comentar / responder):': '// '
                                                                                                                                                             'Feedback '
                                                                                                                                                             'for '
                                                                                                                                                             'comment '
                                                                                                                                                             'likes, '
                                                                                                                                                             'posts, '
                                                                                                                                                             'and '
                                                                                                                                                             'replies',
                                                                                 '// Erro real do player OU sem info: mostra motivo + Tentar de novo que limpa cache e recarrega (retryCurrent).': '// '
                                                                                                                                                                                                   'If '
                                                                                                                                                                                                   'playback '
                                                                                                                                                                                                   'fails '
                                                                                                                                                                                                   'or '
                                                                                                                                                                                                   'metadata '
                                                                                                                                                                                                   'is '
                                                                                                                                                                                                   'missing, '
                                                                                                                                                                                                   'show '
                                                                                                                                                                                                   'the '
                                                                                                                                                                                                   'reason '
                                                                                                                                                                                                   'and '
                                                                                                                                                                                                   'offer '
                                                                                                                                                                                                   'a '
                                                                                                                                                                                                   'retry '
                                                                                                                                                                                                   'that '
                                                                                                                                                                                                   'clears '
                                                                                                                                                                                                   'the '
                                                                                                                                                                                                   'cache '
                                                                                                                                                                                                   'and '
                                                                                                                                                                                                   'reloads.',
                                                                                 '// fica dentro do app; onAccount so abre a tela de login quando deslogado.': '// '
                                                                                                                                                               'onAccount '
                                                                                                                                                               'opens '
                                                                                                                                                               'the '
                                                                                                                                                               'login '
                                                                                                                                                               'screen '
                                                                                                                                                               'only '
                                                                                                                                                               'when '
                                                                                                                                                               'signed '
                                                                                                                                                               'out.',
                                                                                 '// fica no TOPO DA TELA, por cima do painel, e nao dentro do painel.': '// '
                                                                                                                                                         'appears '
                                                                                                                                                         'above '
                                                                                                                                                         'the '
                                                                                                                                                         'panel '
                                                                                                                                                         'at '
                                                                                                                                                         'the '
                                                                                                                                                         'top '
                                                                                                                                                         'of '
                                                                                                                                                         'the '
                                                                                                                                                         'screen.'},
 'app/src/main/kotlin/com/vztechcore/vztune/ui/screens/shorts/ShortsViewModel.kt': {'// -1 e -2: ja estao guardados, nao faz nada.': '// '
                                                                                                                                     'Offsets '
                                                                                                                                     '-1 '
                                                                                                                                     'and '
                                                                                                                                     '-2 '
                                                                                                                                     'are '
                                                                                                                                     'already '
                                                                                                                                     'cached; '
                                                                                                                                     'no '
                                                                                                                                     'work '
                                                                                                                                     'is '
                                                                                                                                     'needed.',
                                                                                    '// -1, -2: KEEP. Nao re-baixa se valido por 30 min, nao apaga ao trocar de pagina.': '// '
                                                                                                                                                                          'Keep '
                                                                                                                                                                          'offsets '
                                                                                                                                                                          '-1 '
                                                                                                                                                                          'and '
                                                                                                                                                                          '-2 '
                                                                                                                                                                          'for '
                                                                                                                                                                          '30 '
                                                                                                                                                                          'minutes '
                                                                                                                                                                          'without '
                                                                                                                                                                          'downloading '
                                                                                                                                                                          'again '
                                                                                                                                                                          'or '
                                                                                                                                                                          'evicting '
                                                                                                                                                                          'them '
                                                                                                                                                                          'on '
                                                                                                                                                                          'page '
                                                                                                                                                                          'changes.',
                                                                                    '// Antes: nao tinha listener de erro -> ficava preto, sem mensagem, Tentar de novo nao fazia nada.': '// '
                                                                                                                                                                                          'Handle '
                                                                                                                                                                                          'player '
                                                                                                                                                                                          'errors '
                                                                                                                                                                                          'instead '
                                                                                                                                                                                          'of '
                                                                                                                                                                                          'leaving '
                                                                                                                                                                                          'a '
                                                                                                                                                                                          'black '
                                                                                                                                                                                          'screen '
                                                                                                                                                                                          'and '
                                                                                                                                                                                          'a '
                                                                                                                                                                                          'nonfunctional '
                                                                                                                                                                                          'retry '
                                                                                                                                                                                          'button.',
                                                                                    '// Comentarios reais (NewPipe), nao sample.': '// '
                                                                                                                                   'Load '
                                                                                                                                   'real '
                                                                                                                                   'comments '
                                                                                                                                   'through '
                                                                                                                                   'NewPipe '
                                                                                                                                   'rather '
                                                                                                                                   'than '
                                                                                                                                   'using '
                                                                                                                                   'sample '
                                                                                                                                   'data.',
                                                                                    '// Erro do player: quando ExoPlayer falha (403, formato expirou), mostra Tentar de novo de verdade.': '// '
                                                                                                                                                                                           'Expose '
                                                                                                                                                                                           'a '
                                                                                                                                                                                           'working '
                                                                                                                                                                                           'retry '
                                                                                                                                                                                           'when '
                                                                                                                                                                                           'ExoPlayer '
                                                                                                                                                                                           'reports '
                                                                                                                                                                                           'an '
                                                                                                                                                                                           'error, '
                                                                                                                                                                                           'such '
                                                                                                                                                                                           'as '
                                                                                                                                                                                           'HTTP '
                                                                                                                                                                                           '403 '
                                                                                                                                                                                           'or '
                                                                                                                                                                                           'an '
                                                                                                                                                                                           'expired '
                                                                                                                                                                                           'format.',
                                                                                    '// FIX SINGLETON: infos e cache vivem no ShortsCacheHolder (1 so pro app), nao 1 por ViewModel.': '// '
                                                                                                                                                                                       'Keep '
                                                                                                                                                                                       'metadata '
                                                                                                                                                                                       'and '
                                                                                                                                                                                       'caching '
                                                                                                                                                                                       'in '
                                                                                                                                                                                       'the '
                                                                                                                                                                                       'app-wide '
                                                                                                                                                                                       'ShortsCacheHolder, '
                                                                                                                                                                                       'not '
                                                                                                                                                                                       'in '
                                                                                                                                                                                       'each '
                                                                                                                                                                                       'ViewModel.',
                                                                                    '// Fallback de streams: quando o stream atual falha (403 / formato), tenta o proximo da lista antes de mostrar erro.': '// '
                                                                                                                                                                                                            'Try '
                                                                                                                                                                                                            'the '
                                                                                                                                                                                                            'next '
                                                                                                                                                                                                            'stream '
                                                                                                                                                                                                            'after '
                                                                                                                                                                                                            'a '
                                                                                                                                                                                                            'playback '
                                                                                                                                                                                                            'or '
                                                                                                                                                                                                            'format '
                                                                                                                                                                                                            'failure '
                                                                                                                                                                                                            'before '
                                                                                                                                                                                                            'showing '
                                                                                                                                                                                                            'an '
                                                                                                                                                                                                            'error.',
                                                                                    '// SINGLE: sem feed, sem prefetch. So carrega o Short atual.': '// '
                                                                                                                                                    'Single-item '
                                                                                                                                                    'mode '
                                                                                                                                                    'loads '
                                                                                                                                                    'only '
                                                                                                                                                    'the '
                                                                                                                                                    'current '
                                                                                                                                                    'Short, '
                                                                                                                                                    'without '
                                                                                                                                                    'a '
                                                                                                                                                    'feed '
                                                                                                                                                    'or '
                                                                                                                                                    'prefetching.',
                                                                                    '// Se deslizar rapido, cancela e nao faz pedido. Fura os 5 minutos de cache.': '// '
                                                                                                                                                                    'Cancel '
                                                                                                                                                                    'the '
                                                                                                                                                                    'request '
                                                                                                                                                                    'on '
                                                                                                                                                                    'rapid '
                                                                                                                                                                    'swipes. '
                                                                                                                                                                    'This '
                                                                                                                                                                    'path '
                                                                                                                                                                    'bypasses '
                                                                                                                                                                    'the '
                                                                                                                                                                    'five-minute '
                                                                                                                                                                    'cache.'},
 'core/src/main/kotlin/com/vztechcore/vztune/core/domain/music/Track.kt': {'// Canal / video YouTube (NewPipe StreamInfoItem). Null quando nao vem do YouTube': '// '
                                                                                                                                                                'YouTube '
                                                                                                                                                                'channel '
                                                                                                                                                                'or '
                                                                                                                                                                'video '
                                                                                                                                                                'metadata '
                                                                                                                                                                'from '
                                                                                                                                                                'a '
                                                                                                                                                                'NewPipe '
                                                                                                                                                                'StreamInfoItem. '
                                                                                                                                                                'Null '
                                                                                                                                                                'for '
                                                                                                                                                                'non-YouTube '
                                                                                                                                                                'items',
                                                                           '// ou quando o NewPipe nao expoe. Usado nos cards de canal e nos Shorts.': '// '
                                                                                                                                                       'or '
                                                                                                                                                       'when '
                                                                                                                                                       'NewPipe '
                                                                                                                                                       'does '
                                                                                                                                                       'not '
                                                                                                                                                       'expose '
                                                                                                                                                       'it. '
                                                                                                                                                       'Used '
                                                                                                                                                       'by '
                                                                                                                                                       'channel '
                                                                                                                                                       'cards '
                                                                                                                                                       'and '
                                                                                                                                                       'Shorts.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/innertube/Innertube.kt': {'// Usado para o player (streaming / metadados técnicos)': '// '
                                                                                                                                       'Used '
                                                                                                                                       'by '
                                                                                                                                       'the '
                                                                                                                                       'player '
                                                                                                                                       'for '
                                                                                                                                       'streaming '
                                                                                                                                       'and '
                                                                                                                                       'technical '
                                                                                                                                       'metadata.',
                                                                            '// Usado para search, browse, álbum, playlist, artist': '// '
                                                                                                                                     'Used '
                                                                                                                                     'for '
                                                                                                                                     'search, '
                                                                                                                                     'browse, '
                                                                                                                                     'album, '
                                                                                                                                     'playlist, '
                                                                                                                                     'and '
                                                                                                                                     'artist '
                                                                                                                                     'requests.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/music/MusicRepository.kt': {'// PART 6 - Facade unificada: ViewModels usam so MusicRepository, nao YouTubeRepository direto.': '// '
                                                                                                                                                                                 'ViewModels '
                                                                                                                                                                                 'use '
                                                                                                                                                                                 'MusicRepository '
                                                                                                                                                                                 'as '
                                                                                                                                                                                 'the '
                                                                                                                                                                                 'shared '
                                                                                                                                                                                 'facade '
                                                                                                                                                                                 'instead '
                                                                                                                                                                                 'of '
                                                                                                                                                                                 'calling '
                                                                                                                                                                                 'YouTubeRepository '
                                                                                                                                                                                 'directly.',
                                                                              '// PART FIX PLAYLIST VALIDATE - Playlist YouTube nao passa pelo YT Music: YT Music nao carrega playlist de usuario do YouTube, entao validar por ele descartava tudo.': '// '
                                                                                                                                                                                                                                                       'Validate '
                                                                                                                                                                                                                                                       'YouTube '
                                                                                                                                                                                                                                                       'playlists '
                                                                                                                                                                                                                                                       'with '
                                                                                                                                                                                                                                                       'the '
                                                                                                                                                                                                                                                       'YouTube '
                                                                                                                                                                                                                                                       'source. '
                                                                                                                                                                                                                                                       'YouTube '
                                                                                                                                                                                                                                                       'Music '
                                                                                                                                                                                                                                                       'does '
                                                                                                                                                                                                                                                       'not '
                                                                                                                                                                                                                                                       'load '
                                                                                                                                                                                                                                                       'all '
                                                                                                                                                                                                                                                       'YouTube '
                                                                                                                                                                                                                                                       'user '
                                                                                                                                                                                                                                                       'playlists.',
                                                                              '// e uma busca nova (loadMore=false) recria a sessão daquela aba.': '// '
                                                                                                                                                   'and '
                                                                                                                                                   'a '
                                                                                                                                                   'new '
                                                                                                                                                   'search '
                                                                                                                                                   '(loadMore=false) '
                                                                                                                                                   'recreates '
                                                                                                                                                   'the '
                                                                                                                                                   'session '
                                                                                                                                                   'for '
                                                                                                                                                   'that '
                                                                                                                                                   'tab.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/player/PlayerController.kt': {'// Fila normal (playlist/álbum/busca) cancela o rádio.': '// '
                                                                                                                                          'Switching '
                                                                                                                                          'to '
                                                                                                                                          'a '
                                                                                                                                          'regular '
                                                                                                                                          'queue '
                                                                                                                                          'from '
                                                                                                                                          'a '
                                                                                                                                          'playlist, '
                                                                                                                                          'album, '
                                                                                                                                          'or '
                                                                                                                                          'search '
                                                                                                                                          'stops '
                                                                                                                                          'radio.',
                                                                                '// Rádio infinito: fila acabou -> busca mais um lote e continua, nunca pausa.': '// '
                                                                                                                                                                 'If '
                                                                                                                                                                 'the '
                                                                                                                                                                 'radio '
                                                                                                                                                                 'queue '
                                                                                                                                                                 'ends, '
                                                                                                                                                                 'fetch '
                                                                                                                                                                 'another '
                                                                                                                                                                 'batch '
                                                                                                                                                                 'and '
                                                                                                                                                                 'resume '
                                                                                                                                                                 'playback.',
                                                                                '// Rádio: quando faltam 5 pra acabar, já busca o próximo lote em background.': '// '
                                                                                                                                                                'Prefetch '
                                                                                                                                                                'the '
                                                                                                                                                                'next '
                                                                                                                                                                'radio '
                                                                                                                                                                'batch '
                                                                                                                                                                'when '
                                                                                                                                                                'five '
                                                                                                                                                                'items '
                                                                                                                                                                'remain.',
                                                                                '// acabando, busca o próximo lote e anexa (nunca termina).': '// '
                                                                                                                                              'near '
                                                                                                                                              'the '
                                                                                                                                              'end, '
                                                                                                                                              'fetch '
                                                                                                                                              'another '
                                                                                                                                              'batch '
                                                                                                                                              'and '
                                                                                                                                              'append '
                                                                                                                                              'it '
                                                                                                                                              'to '
                                                                                                                                              'keep '
                                                                                                                                              'radio '
                                                                                                                                              'playing.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/prefs/models/FallowedArtist.kt': {'// Canal do YouTube seguido abre como canal, nao como artista do YT Music.': '// '
                                                                                                                                                                  'Open '
                                                                                                                                                                  'a '
                                                                                                                                                                  'followed '
                                                                                                                                                                  'YouTube '
                                                                                                                                                                  'channel '
                                                                                                                                                                  'as '
                                                                                                                                                                  'a '
                                                                                                                                                                  'channel, '
                                                                                                                                                                  'not '
                                                                                                                                                                  'as '
                                                                                                                                                                  'a '
                                                                                                                                                                  'YouTube '
                                                                                                                                                                  'Music '
                                                                                                                                                                  'artist.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/youtube/YouTubeChannelParser.kt': {'// FIX PLAYLIST CANAL - playlist sem dono mostra so Playlist no card; usa nome do canal.': '// '
                                                                                                                                                                                 'Use '
                                                                                                                                                                                 'the '
                                                                                                                                                                                 'channel '
                                                                                                                                                                                 'name '
                                                                                                                                                                                 'when '
                                                                                                                                                                                 'the '
                                                                                                                                                                                 'playlist '
                                                                                                                                                                                 'card '
                                                                                                                                                                                 'has '
                                                                                                                                                                                 'no '
                                                                                                                                                                                 'owner.',
                                                                                     '// FIX SHORTS CONTINUATION - shorts via aba nao tinha como paginar, agora tem igual videos/playlists': '// '
                                                                                                                                                                                             'Support '
                                                                                                                                                                                             'continuation '
                                                                                                                                                                                             'for '
                                                                                                                                                                                             'the '
                                                                                                                                                                                             'Shorts '
                                                                                                                                                                                             'tab, '
                                                                                                                                                                                             'just '
                                                                                                                                                                                             'as '
                                                                                                                                                                                             'for '
                                                                                                                                                                                             'videos '
                                                                                                                                                                                             'and '
                                                                                                                                                                                             'playlists.',
                                                                                     '// parseChannelPage so le a aba selected=true. Se o YouTube marcar a errada, volta 0.': '// '
                                                                                                                                                                              'parseChannelPage '
                                                                                                                                                                              'reads '
                                                                                                                                                                              'only '
                                                                                                                                                                              'the '
                                                                                                                                                                              'selected '
                                                                                                                                                                              'tab. '
                                                                                                                                                                              'If '
                                                                                                                                                                              'the '
                                                                                                                                                                              'wrong '
                                                                                                                                                                              'tab '
                                                                                                                                                                              'is '
                                                                                                                                                                              'selected, '
                                                                                                                                                                              'no '
                                                                                                                                                                              'items '
                                                                                                                                                                              'may '
                                                                                                                                                                              'be '
                                                                                                                                                                              'returned.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicRepository.kt': {'// 2. Fallback pra busca geral (canal/curador UC...) quando ARTISTS não achou nada': '// '
                                                                                                                                                                        '2. '
                                                                                                                                                                        'Fall '
                                                                                                                                                                        'back '
                                                                                                                                                                        'to '
                                                                                                                                                                        'general '
                                                                                                                                                                        'search '
                                                                                                                                                                        'for '
                                                                                                                                                                        'channels '
                                                                                                                                                                        'or '
                                                                                                                                                                        'curators '
                                                                                                                                                                        'if '
                                                                                                                                                                        'the '
                                                                                                                                                                        'artist '
                                                                                                                                                                        'filter '
                                                                                                                                                                        'returns '
                                                                                                                                                                        'no '
                                                                                                                                                                        'matches.',
                                                                                  '// Agora retorna null e a UI nao abre canal errado.': '// '
                                                                                                                                         'Return '
                                                                                                                                         'null '
                                                                                                                                         'so '
                                                                                                                                         'the '
                                                                                                                                         'UI '
                                                                                                                                         'does '
                                                                                                                                         'not '
                                                                                                                                         'open '
                                                                                                                                         'an '
                                                                                                                                         'unrelated '
                                                                                                                                         'channel.',
                                                                                  '// Devolve com o nome/foto da página verificada (mais confiável que o da busca)': '// '
                                                                                                                                                                     'Use '
                                                                                                                                                                     'the '
                                                                                                                                                                     'verified '
                                                                                                                                                                     'page '
                                                                                                                                                                     'name '
                                                                                                                                                                     'and '
                                                                                                                                                                     'image '
                                                                                                                                                                     'instead '
                                                                                                                                                                     'of '
                                                                                                                                                                     'the '
                                                                                                                                                                     'search '
                                                                                                                                                                     'result '
                                                                                                                                                                     'metadata.',
                                                                                  '// FIX7 threshold: se NENHUM candidato tem nome parecido, nao navega.': '// '
                                                                                                                                                           'Do '
                                                                                                                                                           'not '
                                                                                                                                                           'navigate '
                                                                                                                                                           'if '
                                                                                                                                                           'no '
                                                                                                                                                           'candidate '
                                                                                                                                                           'passes '
                                                                                                                                                           'the '
                                                                                                                                                           'name '
                                                                                                                                                           'similarity '
                                                                                                                                                           'threshold.',
                                                                                  '// FIX7: "Ir para o canal" NUNCA vira artista do YT Music.': '// '
                                                                                                                                                'The '
                                                                                                                                                'Open '
                                                                                                                                                'channel '
                                                                                                                                                'action '
                                                                                                                                                'must '
                                                                                                                                                'not '
                                                                                                                                                'resolve '
                                                                                                                                                'to '
                                                                                                                                                'a '
                                                                                                                                                'YouTube '
                                                                                                                                                'Music '
                                                                                                                                                'artist.',
                                                                                  '// Se ainda falta, busca a pagina "ver tudo" (songsMore) e completa ate 16, sem repetir.': '// '
                                                                                                                                                                              'If '
                                                                                                                                                                              'there '
                                                                                                                                                                              'are '
                                                                                                                                                                              'still '
                                                                                                                                                                              'not '
                                                                                                                                                                              'enough '
                                                                                                                                                                              'tracks, '
                                                                                                                                                                              'fetch '
                                                                                                                                                                              'songsMore '
                                                                                                                                                                              'and '
                                                                                                                                                                              'fill '
                                                                                                                                                                              'the '
                                                                                                                                                                              'list '
                                                                                                                                                                              'up '
                                                                                                                                                                              'to '
                                                                                                                                                                              '16 '
                                                                                                                                                                              'unique '
                                                                                                                                                                              'items.',
                                                                                  '// Se um candidato tem o nome EXATAMENTE igual (case-sensitive), ele ganha - sem gastar browse quando nao tem contexto.': '// '
                                                                                                                                                                                                             'Prefer '
                                                                                                                                                                                                             'an '
                                                                                                                                                                                                             'exact, '
                                                                                                                                                                                                             'case-sensitive '
                                                                                                                                                                                                             'name '
                                                                                                                                                                                                             'match '
                                                                                                                                                                                                             'without '
                                                                                                                                                                                                             'an '
                                                                                                                                                                                                             'extra '
                                                                                                                                                                                                             'browse '
                                                                                                                                                                                                             'request '
                                                                                                                                                                                                             'when '
                                                                                                                                                                                                             'there '
                                                                                                                                                                                                             'is '
                                                                                                                                                                                                             'no '
                                                                                                                                                                                                             'context.'},
 'data/src/main/kotlin/com/vztechcore/vztune/data/ytmusic/YTMusicSearchParser.kt': {'// 2. Dono em texto puro: primeiro segmento que nao e tipo, nem contagem, nem duracao, nem ano/data/views': '// '
                                                                                                                                                                                                 '2. '
                                                                                                                                                                                                 'Plain-text '
                                                                                                                                                                                                 'owner: '
                                                                                                                                                                                                 'use '
                                                                                                                                                                                                 'the '
                                                                                                                                                                                                 'first '
                                                                                                                                                                                                 'segment '
                                                                                                                                                                                                 'that '
                                                                                                                                                                                                 'is '
                                                                                                                                                                                                 'not '
                                                                                                                                                                                                 'a '
                                                                                                                                                                                                 'type, '
                                                                                                                                                                                                 'count, '
                                                                                                                                                                                                 'duration, '
                                                                                                                                                                                                 'year, '
                                                                                                                                                                                                 'date, '
                                                                                                                                                                                                 'or '
                                                                                                                                                                                                 'view '
                                                                                                                                                                                                 'count.'}}

def sha(data):
    return hashlib.sha256(data).hexdigest() if data is not None else None


def file_path(root, rel):
    item = Path(rel)
    if item.is_absolute() or not item.parts or '..' in item.parts:
        raise ValueError('Caminho inválido: '+str(rel))
    path = root/item
    if path.resolve() != path:
        raise ValueError('Link simbólico não aceito: '+str(rel))
    return path


def read(path):
    return path.read_bytes() if path.exists() else None


def atomic(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    mode = stat.S_IMODE(path.stat().st_mode) if path.exists() else None
    with tempfile.NamedTemporaryFile(dir=path.parent, prefix='.vzcleanup-', delete=False) as f:
        tmp = Path(f.name)
    try:
        tmp.write_bytes(data)
        if mode is not None:
            try: tmp.chmod(mode)
            except PermissionError: pass  # Shared Android storage can ignore modes.
        os.replace(tmp,path)
    finally:
        tmp.unlink(missing_ok=True)


def backup_apply(root, changes, base):
    if not changes:return None
    base=base.resolve()
    if base==root or root in base.parents:
        raise ValueError('A pasta de backup deve ficar fora da raiz do projeto.')
    base.mkdir(parents=True,exist_ok=True)
    stamp=datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
    backup=Path(tempfile.mkdtemp(prefix=f'opensource-v2-{stamp}-',dir=base))
    items=[]
    for rel,(old,new,edits) in changes.items():
        if read(file_path(root,rel))!=old:raise ValueError(f'Arquivo mudou após a checagem: {rel}')
        if old is not None:atomic(backup/'original'/rel,old)
        items.append({'path':rel,'before':sha(old),'after':sha(new),'edits':edits})
    atomic(backup/'manifest.json',(json.dumps({'format':1,'root':str(root),'files':items},ensure_ascii=False,indent=2)+'\n').encode())
    done=[]
    try:
        for rel,(old,new,_) in changes.items():
            target=file_path(root,rel)
            if read(target)!=old:raise ValueError(f'Arquivo mudou durante a aplicação: {rel}')
            atomic(target,new);done.append(rel)
    except BaseException:
        for rel in reversed(done):
            old,new,_=changes[rel];target=file_path(root,rel)
            if read(target)!=new:continue
            if old is None:target.unlink()
            else:atomic(target,old)
        raise
    return backup


def restore(root, backup):
    data=json.loads((backup/'manifest.json').read_text(encoding='utf-8'))
    if data.get('format')!=1 or data.get('root')!=str(root):
        raise ValueError('Esse backup não pertence à raiz informada.')
    todo={}
    for entry in data['files']:
        rel=entry['path']; target=file_path(root,rel); now=read(target)
        old=read(file_path(backup/'original',rel)) if entry['before'] else None
        if sha(old)!=entry['before']:raise ValueError(f'Backup inválido para {rel}')
        if now==old:continue
        if sha(now)!=entry['after']:raise ValueError(f'Arquivo editado após a aplicação; restauração interrompida: {rel}')
        todo[target]=(old,now)
    done=[]
    try:
        for target,(old,now) in todo.items():
            if read(target)!=now:raise ValueError(f'Arquivo mudou durante a restauração: {target}')
            if old is None:target.unlink()
            else:atomic(target,old)
            done.append(target)
    except BaseException:
        for target in reversed(done):
            old,now=todo[target]
            if read(target)==old:atomic(target,now)
        raise
    print(f'Restauração concluída: {len(todo)} arquivo(s).')



# Recognize raw strings, quoted literals, and comments. Handle nested Kotlin block comments.
START = re.compile(r'''"""|"|'|//|/\*''')
BLOCK = re.compile(r'/\*|\*/')
QUOTED = {q: re.compile(r'(?:\\[^\r\n]|[^\\\r\n'+q+r'])*'+q) for q in ('"', "'")}

def comment_ranges(text):
    pos = 0
    while True:
        m = START.search(text, pos)
        if not m:
            return
        kind = m[0]
        pos = m.end()
        if kind == '//':
            end = text.find('\n', pos)
            end = len(text) if end < 0 else end
            yield m.start(), end
            pos = end
        elif kind == '/*':
            depth = 1
            while depth:
                closing = BLOCK.search(text, pos)
                if not closing:
                    raise ValueError('Comentário de bloco incompleto')
                pos = closing.end()
                depth += 1 if closing[0] == '/*' else -1
        elif kind == '"""':
            end = text.find(kind, pos)
            if end < 0:
                raise ValueError('String multilinha incompleta')
            pos = end + 3
        else:
            end = QUOTED[kind].match(text, pos)
            if not end:
                raise ValueError('Literal não reconhecido; arquivo preservado')
            pos = end.end()

def workflow_signature(text):
    # Ignore only full-line comments, retaining indents and non-comment content.
    return hashlib.sha256('\n'.join(x.rstrip() for x in text.splitlines()
        if x.strip() and not x.lstrip().startswith('#')).encode()).hexdigest()

def change(text, rel):
    rules = RULES[rel]
    if rel == WORKFLOW:
        if workflow_signature(text) != WORKFLOW_SIGNATURE:
            raise ValueError('o conteúdo do workflow mudou em relação à base revisada')
        spans = [(m.start(), m.end()) for m in re.finditer(r'(?m)^[ \t]*#[^\r\n]*',text)]
    else:
        spans = list(comment_ranges(text))
    parts, last, count = [], 0, 0
    for start, end in spans:
        if text[text.rfind('\n',0,start)+1:start].strip():
            continue
        segment = text[start:end]
        marker = segment.strip()
        if marker not in rules:
            continue
        a = start + len(segment) - len(segment.lstrip())
        b = start + len(segment.rstrip())
        parts.extend((text[last:a],rules[marker]))
        last = b
        count += 1
    return ''.join(parts)+text[last:],count

def plan(root):
    changes = {}
    for rel in RULES:
        target = file_path(root,rel)
        raw = read(target)
        if raw is None:
            print(f'Ignorado (ausente): {rel}')
            continue
        try:
            text = raw.decode('utf-8')
            new, count = change(text,rel)
        except (UnicodeError, ValueError) as exc:
            print(f'Ignorado: {rel}: {exc}')
            continue
        if count:
            changes[rel] = (raw,new.encode('utf-8'),[f'{count} comentários'])
            print(f'{count:3}  {rel}')
    return changes

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('projeto', nargs='?', type=Path, default=ROOT)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--apply', action='store_true')
    mode.add_argument('--restore', type=Path, metavar='PASTA_BACKUP')
    parser.add_argument('--backup-dir', type=Path, default=BACKUP)
    args = parser.parse_args()
    root = args.projeto.expanduser().resolve()
    if not (root/'app/build.gradle.kts').is_file():
        raise ValueError('Informe a raiz do VzTune (onde existe app/build.gradle.kts).')
    if args.restore:
        backup = args.restore.expanduser().resolve()
        manifest = json.loads((backup/'manifest.json').read_text(encoding='utf-8'))
        if any(item['path'] not in RULES for item in manifest['files']):
            raise ValueError('Backup não pertence a esta atualização.')
        restore(root,backup)
        return
    changes = plan(root)
    print(f'{len(changes)} arquivo(s) com alterações previstas.')
    if not args.apply:
        print('Somente checagem. Nenhum arquivo alterado.')
    elif changes:
        print('Aplicado. Backup:', backup_apply(root,changes,args.backup_dir.expanduser()))
    else:
        print('Nenhuma alteração aplicada.')

if __name__ == '__main__':
    try:
        main()
    except (ValueError, KeyError, OSError) as exc:
        sys.exit(f'Erro: {exc}')
