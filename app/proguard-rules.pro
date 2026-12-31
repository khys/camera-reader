# スキャン R8 keep ルール（v1.4 で minify 有効化）
#
# 確認した範囲では追加の keep は不要:
# - Application / Activity / ウィジェットプロバイダは
#   マニフェストから参照されるため R8 が保持する。
# - CameraX / ML Kit / Glance はそれぞれ consumer ルールを
#   同梱しており（ML Kit のモデル・ネイティブ連携、Glance の
#   ActionCallback 復元など）、アプリ側で追加指定は不要。
#   実機（Rakuten Hand）で minify 済みビルドの読み取り・
#   ウィジェットタップまで確認する。
# - リフレクションでクラス名を組み立てる箇所、
#   Gson/Moshi 等のシリアライズ、enum の valueOf 依存はない。
# - 履歴・設定の JSON は org.json（Android フレームワーク）で、
#   キー文字列で読み書きするだけなので難読化の影響を受けない。
#   保存形式も従来どおり。
# - 価格チェッカー連携は相手のパッケージ名＋アクション名の
#   文字列で、クラス名に依存しない。
#
# 診断レポートのクラッシュ記録（例外クラスとフレーム）が読めるよう、
# ソースファイル名と行番号だけは残す。
-keepattributes SourceFile,LineNumberTable
