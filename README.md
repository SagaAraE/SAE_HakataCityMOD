# SAE_HakataCityMOD

Minecraft 1.7.10（Forge）向けのmodです。いまは放送機能だけが入っています。

- **車内放送**：車掌マイクを持って、運転台または先頭・最後尾車両の乗務員室で送信キーを押すと、編成の車内に放送します（KaizPatchX 併用）。
- **駅放送**：駅マイクを持って送信キーを押すと、同じチャンネルの駅放送スピーカーから放送します。スピーカーに近いほど大きく聞こえます。
- **遠隔放送**：遠隔放送装置にレッドストーン信号を入れると、リソースパック（HakataCityRpack）の放送音声を組み合わせたパターンを流します（信号の強さで1〜15を選択）。

使い方は [docs/README.txt](docs/README.txt) を参照してください。

## ビルド

GitHub Actions でビルドします。`main` へのプッシュでビルドし、`0.0.1` のようなタグを付けると Releases に jar と README.txt が載ります。

ローカルでビルドする場合は `./gradlew build`（JDK 25）。KaizPatchX とはリフレクションで連携するので、ビルドに KaizPatchX の jar は要りません。

## ライセンス

CC BY-NC 3.0（ビルドスクリプトは MIT。詳しくは [LICENSE](LICENSE)）。作者：SagaAraE
