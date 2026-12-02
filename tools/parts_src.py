# 対照表（伯方放送システム パーツリスト）をmod用の parts.tsv にするための元データ。
# 形式: (シート名, [(区分, 声, カテゴリ, ID, 内容), ...])  声 "fm" = 女声/男声の両方
FM = "fm"
S = []

S.append(("駅-接近メロディ類", [("sta","s","aml",i,t) for i,t in enumerate([
 "♪4音チャイム(ピンポンパンポン↑)","♪停車列車入線チャイムA","♪停車列車入線チャイムB","♪停車列車接近チャイムA","♪停車列車接近チャイムB","♪通過列車接近チャイム"])]))

dml = {4:"♪Smiling-Swinging‼ A",5:"♪Smiling-Swinging‼ B",6:"♪Smiling-Swinging‼ C",7:"♪Smiling-Swinging‼ D",17:"♪ベル",18:"♪ベル",19:"♪ベル",20:"♪ベル"}
S.append(("駅-発車メロディ類", [("sta","s","dml",i,dml.get(i,"")) for i in range(21)]))

smp = ["1番線 通過列車接近放送","1番線 停車列車接近放送","2番線 通過列車接近放送","2番線 停車列車接近放送","3番線 通過列車接近放送","3番線 停車列車接近放送","4番線 通過列車接近放送","4番線 停車列車接近放送"]
rows = [("sta",FM,"smp",i,t) for i,t in enumerate(smp)]
rows += [("t_sta",FM,"smp",i,t) for i,t in enumerate(["1番線 停車列車接近放送","2番線 停車列車接近放送","3番線 停車列車接近放送","4番線 停車列車接近放送"])]
rows += [("sta","a","spa",0,"【特殊放送】遅延 お詫び")]
rows += [("sta","a","enl",i,"【啓発放送】"+t) for i,t in enumerate(["お声がけ","危険物","特別警戒","非常ボタン","優先座席","寺坂警察署より","伯方の環境問題","千代田ステラ"])]
S.append(("駅-簡易放送＆啓発放送", rows))

var = ["みなさま","まもなく","お待たせいたしました","先発","次発","列車が","列車でございます","列車は","この","どちらへもまいりません",
"ご乗車にならないよう願います","到着いたします","到着の列車は","通過いたします","発車いたします","扉が閉まります","危険ですから","黄色い線の内側へお下がりください","白線の内側へお下がりください","ホーム柵から離れてお待ちください",
"ご注意願います","電車とホームとの間が広く開いている所がございます","足元にご注意願います","ホーム","前寄りには","後寄りには","止まりません","です","で、ございます","各駅に停車いたします",
"各駅に停車したのち","最終","方面","停車中の列車は","発車までしばらくお待ち願います","ご乗車の方はお急ぎ願います","2扉車でございます","乗車位置","2列に並んで","3列に並んで",
"5列に並んで","お待ち願います","連結をいたします","切り離しをいたします","国際展示場へお越しの方は","バスをご利用ください","毎度ご乗車ありがとうございます","ご利用の方は","ホーム中程の","ホーム前寄りの",
"ホーム後よりの","連絡通路をご利用願います","連絡階段をご利用願います","東西線","南北線","伯方港線","電車が到着いたします","電車が通過いたします","停車駅は"]
S.append(("駅-放送類①", [("sta",FM,"var",i,t) for i,t in enumerate(var)]))

pla = []
for n in range(1,5):
    for suf in ["に","を","から","の"]:
        pla.append("%d番線%s" % (n,suf))
S.append(("駅-放送類②(番線)", [("sta",FM,"pla",i,t) for i,t in enumerate(pla)]))

fo = ["新開地","春日道","水神","寺坂","桂","南桂","東山公園","国学院前","桃川台","千代田","南伯方学園都市","湊川桜宮","湊川遊園前","北湊中央","東元町","七番町","桜ノ道","ドーム前","伯方西","一乗葉山公園","西桂山手"]
S.append(("駅-放送類③(行先)", [("sta",FM,"for",i,t+"ゆきが") for i,t in enumerate(fo)]))

so = ["各駅停車が","各駅停車でございます","準急行が","準急行でございます","急行が","急行でございます","特急が","特急でございます","通勤特急が","通勤特急でございます","回送車が","回送車でございます","当駅どまりの"]
S.append(("駅-放送類④(種別)", [("sta",FM,"sor",i,t) for i,t in enumerate(so)]))

pno = []
for n in range(1,9):
    pno += ["%d番から" % n, "%d番で" % n]
S.append(("駅-放送類⑤(乗車位置番号)", [("sta",FM,"pno",i,t) for i,t in enumerate(pno)]))

st = ["新開地","春日道","江守川","水神","寺坂","笹久保公園","桂","南桂","東山公園","新淡路","国学院前","桃川台","伯方南","千代田","山雲寺","新如月","南伯方学園都市","国際展示場前","ドーム前","桜ノ道","東元町","磯上公園","湊川桜宮","湊川遊園前","遊園山口","北湊山下","有馬北宮東","電鉄住吉","周央口大野","望月","北湊中央"]
snm = []
for n in st:
    snm += [n, n+"から", n+"まで"]
S.append(("駅-放送類⑥(駅名)", [("sta",FM,"snm",i,t) for i,t in enumerate(snm)]))

strs = []
for n in range(1,5):
    strs += ["♪ %d号線 接近放送" % n, "%d号線 発車放送" % n]
S.append(("駅【旧STR区間】-放送類", [("str","f","sta",i,t) for i,t in enumerate(strs)]))

hhr = ["♪ 啓発放送(定期券)","♪ 啓発放送(線路側の通行)","♪ 啓発放送(お手伝い)","【到着放送】急行 南伯方学園都市","【到着放送】急行 四州千代田","【到着放送】急行 国学院前","【到着放送】急行 宮東口",
"【到着放送】普通 南伯方学園都市","【到着放送】普通 四州千代田","【到着放送】普通 国学院前","【到着放送】普通 宮東口","【到着放送】普通 桃川台","【到着放送】湊川桜宮"]
S.append(("駅【旧伯方高速区間】-放送類", [("hhr","f","sta",i,t) for i,t in enumerate(hhr)]))

smd1 = ["(簡易)望月方面行き 停車接近","(簡易)望月方面行き 通過接近","(簡易)湊川桜宮方面行き 停車接近","(簡易)湊川桜宮方面行き 通過接近"]
for n in range(1,5):
    smd1 += ["%d号線 停車列車接近放送" % n, "%d号線 当駅止め接近放送" % n, ""]
rows = [("smd","f","sta",i,t) for i,t in enumerate(smd1)]
rows.append(("smd",FM,"sta",100,"扉が閉まります。扉にご注意ください。"))
S.append(("駅【下電】-放送類①(簡易型)", rows))

S.append(("駅【下電】-放送類②", [("smd","f","var",i,t) for i,t in enumerate(["みなさま","到着の電車は","ご乗車の際は足元にご注意ください","お待たせしました","ただいま発車します。","扉が閉まります。ご注意ください。","電車が発車します。","地下鉄方面"])]))

gl = []
for n in range(1,5):
    gl += ["%d号線" % n, "%d号線に" % n, "%d号線から" % n]
S.append(("駅【下電】-放送(号線)", [("smd","f","pla",i,t) for i,t in enumerate(gl)]))

S.append(("駅【下電】-放送(種別)", [("smd","f","sor",i,t) for i,t in enumerate(["普通車","準急","快速","急行","特急","S特急","区間特急","直通特急","区間準急","区間急行","区間快速","快速急行","快速特急","回送列車","臨時列車"])]))

sf = ["湊川桜宮","北湊中央","望月","新都市口","住吉","有馬北宮東","北湊山下","湊川遊園前","新西園","周央口大野","北住吉","遊園山口","新開地","春日道","寺坂","桂","南桂","東山公園","国学院前","桃川台","四州千代田","南伯方学園都市"]
S.append(("駅【下電】-放送(行先)", [("smd","f","for",i,t+"行き") for i,t in enumerate(sf)]))

S.append(("駅【下電】-効果音類", [("smd","s","sse",i,t) for i,t in enumerate(["発車ブザー(8秒)","発車ブザー(30秒)","発車ブザー(60秒)","発車ベル(14秒)","接近ブザー(40秒)","発車ベル(5秒)","発車ブザー(5秒)"])]))

S.append(("車内-放送チャイム類", [("itc","s","iml",i,t) for i,t in enumerate(["♪メロディチャイム","♪メロディチャイム","♪メロディチャイム","♪4音チャイム(ピンポンパンポン↓)","♪4音チャイム(ピンポンパンポン↑)","♪メロディチャイム","♪メロディチャイム"])]))

iv = ["お待たせしました","お忘れ物が無いようご注意ください","この電車は","この電車はこの駅まで","まもなく","各駅に停車します",
"駆け込み乗車は危険ですのでおやめください。皆様のご協力をお願いします。",
"お客様にお知らせします。次の駅では、可動式安全柵の設置工事を行っております。ご迷惑をおかけしますが、ご理解とご協力をお願いします。",
"次は","終点です","新開地方面へお越しの方は、同じホームでお待ち下さい。","千代田、南伯方学園都市方面へお越しの方は、同じホームでお待ち下さい。","電車が揺れますので、ご注意下さい。",
"南伯方学園都市方面へお越しの方は、同じホームでお待ち下さい。","発車までしばらくお待ちください","本日は、伯方市営地下鉄をご利用いただき、ありがとうございました。","本日は、伯方市営地下鉄ご利用いただき、ありがとうございます。",
"毎度ご乗車、ありがとうございます。","この電車は、次までです。","なお、電車とホームの間が広く空いている所があります。足元にご注意ください。","地下鉄線内の停車駅は","終着",
"電鉄四州海峡線、電鉄伯方港湾線、国鉄線伯方南駅方面は、次でお降りください。","電鉄椎名線をご利用のお客様は、お乗り換えください。","東西線をご利用のお客様は、向かい側の電車にお乗り換えください。",
"南北線をご利用のお客様は、向かい側の電車にお乗り換えください。","","",
"地下鉄東西線では自動運転を行っています。発車音が鳴り終わりますと扉が閉まりますので、無理なご乗車はおやめください。事故防止にご協力をお願いします。","",
"ご乗車の際は、扉付近に立ち止まらず車内の中程にお進みください。","座席で足を組んだり投げ出したりされますと、通路が狭くなるだけでなく、歩行するお客様の御迷惑となりますので、おやめください。",
"扉に手を触れていると、開くときに引き込まれる恐れがありますので扉に手を触れないよう、ご注意ください。",
"皆様にお願いします。踏切を渡る際、警報機が鳴り始めてからの横断は非常に危険ですのでおやめください。踏切事故防止に、ご協力をお願いします。",
"自転車の路上放置は、皆さまに迷惑がかかりますので、自転車置き場をご利用ください。","非常時は、落ち着いて、乗務員の指示に従って行動してください。"]
S.append(("車内-放送類①", [("itc","f","var",i,t) for i,t in enumerate(iv)]))

isn = ["桂","江守川","国学院前","笹久保公園","寺坂","春日道","新開地","新淡路","水神","千代田","東山公園","桃川台","南桂"]
rows = [("itc","f","snm",i,"%s、%sです" % (t,t)) for i,t in enumerate(isn)]
isn2 = ["山雲寺","東元町","伯方南","新如月","南伯方学園都市","磯上公園","湊川桜宮","七番町","賀喜西口","東海新道","ドーム前","桜ノ道","上汐利","浦代新町","西桂山手","夢野町","平野","西野山公園","南区役所","一乗葉山公園","伯方西"]
rows += [("itc","f","snm",13+i,"%s、%sです。" % (t,t)) for i,t in enumerate(isn2)]
S.append(("車内-放送類②(駅名)", rows))

ifo = ["桂","国学院前","寺坂","春日道","新開地","水神","千代田","東山公園","桃川台","南伯方学園都市","湊川桜宮"]
rows = [("itc","f","for",i,t+"ゆきです") for i,t in enumerate(ifo)]
rows += [("itc","f","for",11+i,t+"ゆきです。") for i,t in enumerate(["湊川遊園前","北湊中央","七番町","ドーム前","桜ノ道","西桂山手","一乗葉山公園","伯方西","南桂"])]
rows.append(("itc","f","for",207,"千代田方面"))
S.append(("車内-放送類③(行先)", rows))

S.append(("車内-放送類④(種別)", [("itc","f","sor",i,t) for i,t in enumerate(["各駅停車です","急行です","準急行です","通勤特急です","特急です","普通車です","区間急行です"])]))

rows = [("itc","f","exi",i,t) for i,t in enumerate(["右側の扉が開きます。ご注意ください。","左側の扉が開きます。ご注意ください。","出口は右側です。","出口は右側に変わります。","出口は左側です。","出口は左側に変わります。"])]
rows += [("itc","ef","exi",i,t) for i,t in enumerate(["Doors on left side will open.","Doors on right side will open.","Please be caraful the train doors."])]
S.append(("車内-放送類⑤(出口の方向)", rows))

nx = ["東元町","新開地","水神","寺坂","桂","東山公園","国学院前","伯方南","桃川台","千代田","湊川桜宮"]
S.append(("車内-放送類⑥(〇〇の次は)", [("itc","f","snx",i,t+"の次は") for i,t in enumerate(nx)]))
S.append(("車内-放送類⑦(〇〇に停まります)", [("itc","f","sst",i,t+"に停まります") for i,t in enumerate(nx)]))

en = ["Chiyoda","Emorigawa","Haruhimichi","Higashiyama-park","Katsura","Kokugakuin-mae","Minami hakata Gakuen Toshi","Minami-Katsura","Momokawadai","Sasakubo-park","Shin Awaji","Shinkaichi","Suijin","Terasaka",
"Sanunji","Hakata-Minami","Shin Kisaragi","Higashi-Motomachi","Minatogawa Sakuramiya","Minatogawa-Yuenmae","Kitamitanto-Chuo","Isogami-park","Nanabancho","Kaki-Nishiguchi","Dome mae","Sakuranomichi",
"Kamishiori","Urashiroshinmachi","Nishikatsura yamate","Yumenocho","Nishinoyama-park","Minami Ward Office","Ichijohayama-park","Hakata-Nishi","Tokai-Shimmichi"]
S.append(("車内-放送類⑧(駅名-英語)", [("itc","ef","snm",i,t) for i,t in enumerate(en)]))

ssn = ["N-%02d" % n for n in range(10,27)] + ["N-09","N-27","N-08"]
S.append(("車内-放送類⑨(駅番号-英語)", [("itc","ef","ssn",i,t) for i,t in enumerate(ssn)]))

ev = ["For passengers heading toward Chiyoda and Minami Hakata Gakuen Toshi Please wait at platform.","For passengers heading toward Minami Hakata Gakuen Toshi Please wait at platform.",
"For passengers heading toward Shinkaichi Please wait at platform.","our final stop.","Please change here for the","Thank you for riding with Hakata City Subway today.","Thank you for riding with Hakata City Subway",
"The next station is","The next stop is","This Commuter Limited Express train is bound for","This Express train is bound for","This Limited Express train is bound for","This Semi-Express train is bound for",
"This stop is","This train is bound for","This train will go not further than this station.","We will be departing soon.","We will be stopping at","We will soon be arraiving at","Station Number",
"after arriving at","Harber Line and National rail services.","Shiina-Line National rail services.","","","towards Hakata west railway station.","towards Hakata port.","Line 4"]
S.append(("車内-放送類⑩", [("itc","ef","var",i,t) for i,t in enumerate(ev)]))

adv = ["湊川桜宮駅(※磯上公園→湊川桜宮で使用してください。下電側からの列車では使用しません)","磯上公園駅","東元町駅","新開地駅","","江守川駅","水神駅","寺坂駅","笹久保公園駅","桂駅","南桂駅","東山公園駅","新淡路駅","国学院前駅","山雲寺駅","桃川台駅","伯方南駅","千代田駅","新如月駅","南伯方学園都市駅"]
S.append(("車内-放送類⑪(広告)", [("itc","f","adv",i,t) for i,t in enumerate(adv)]))

S.append(("車内-放送類⑫(スポット放送)", [("itc","f","spt",i,t) for i,t in enumerate(["信号待ち","時間調整","ダイヤ乱れ","♪ 次駅で運行打切","♪ 行き先を変更"])]))

its = ["本日も、下田電車をご利用いただきまして、ありがとうございます。","本日も、下田電車をご利用いただきまして、ありがとうございました。","次は","出口は左側です。","出口は右側です。","両側の扉を開きます。",
"お忘れ物のないようご注意ください。","電車とホームの間が空いておりますので、足元にご注意ください。","遊園山口、麻代方面へお越しの方は、お乗り換えください。","この電車は","湊川遊園前止まりです。",
"遊園山口方面は④・⑤号線、麻代方面は⑥・⑦号線へお越しください。","終着"]
S.append(("車内【下電】-放送類①", [("its","f","var",i,t) for i,t in enumerate(its)]))
S.append(("車内【下電】-放送類②(駅名)", [("its","f","snm",i,t) for i,t in enumerate(["湊川桜宮、湊川桜宮です。","湊川北小路、市役所前です。","丸山、丸山です。","板屋、板屋です。","湊川遊園前、遊園前です。"])]))
S.append(("車内【下電】-放送類③(種別)", [("its","f","sor",i,t) for i,t in enumerate(["各駅停車","快速","準急","急行","S特急"])]))
itf = ["春日道","新開地","四州千代田","南桂","桂","南伯方学園都市","寺坂","桃川台","東山公園","国学院前","望月","北湊中央","新都市口","住吉","有馬北宮東","北湊山下","湊川遊園前","湊川桜宮","新西園","周央口大野","北住吉","遊園山口"]
S.append(("車内【下電】-放送類④(行先)", [("its","f","for",i,t+"行きです。") for i,t in enumerate(itf)]))
S.append(("効果音類", []))
