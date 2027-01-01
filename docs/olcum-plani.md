# A55Opti için çalışma ve test sırası

0.11.0 temel alınmıştır. Başarı ölçütü, aynı uygulama sürümünde tekrarlanabilir bir açılış kazancı ve gereksiz derleme yapılmamasıdır. Aday sayısı tek başına başarı ölçütü değildir.

## 1. Kullanım sayacını düzelt

- Kurulum ve güncelleme zamanlarından sonrakiyle başla. Sınırı aşan bir oturumda yalnızca sonraki süreyi say. Önceden başlayan oturuma yeni giriş ekleme.
- Aynı paketin çakışan ön plan aralıklarını birleştir. Ekran kapanması ve yeniden başlatma gibi kesintilerde açık aralıkları sonlandır. Gece yarısını aşan kullanımı yerel takvim günlerine böl.
- Android'in toplu kullanım dilimini başlangıç tarihine yazarak başka güne taşan olaylarla birleştirme. Aynı zaman aralığında tek kaynak kullan. Güncelleme sınırını kesen bir toplamdaki kullanım ayrıştırılamıyorsa kesin süre üretme. Veri eksikliğini gerçek sıfırdan ayır.
- Eski günlük sayaçları yeni hesaba taşımadan ayrı tut. Farklı uygulama sürümlerini ayır. Önceki ölçüm sonuçlarını ve ayarları koru. Aynı tarama tekrarlandığında toplam artmamalı.

**Geçiş testi** — 17.56'da başlayan iki güne yayılmış dilim ve ertesi gün 144 saniyelik tek oturum toplam 144 saniye ve bir aktif gün vermeli. 22.16'da güncellenen uygulamanın 22.15–22.18 oturumu 120 saniye ve sıfır yeni giriş vermeli. 23.59–00.01 oturumu iki güne 60'ar saniye yazmalı. Aynı kayıtları ikinci kez işle. 14 ve 30 günlük pencerelerde eski sürümden süre taşınmadığını kontrol et.

## 2. Testlerin kendi kullanımını ayır

A-B-A başlamadan önce paketi, sürümü ve başlangıç zamanını yerel olarak kaydet. Başarı, iptal, ısınma, hata ve işlem kesilmesi yollarında oturumu kapat. Yalnızca hedefin test aralığını dışla. Olaylar eksikse toplu süreyi tekrar ekleme. Eski testlerin başlama saati belli değilse tahmini süre çıkarma.

**Geçiş testi** — Yapay 33 açılış ve ek denemeler adaylık süresine veya giriş sayısına katkı vermemeli. Test öncesi ve sonrasındaki gerçek kullanım korunmalı. Bunu önce kayıt oynatarak doğrula.

## 3. Kararları güncellemeler boyunca karşılaştır

İlk iki işten sonra aynı girdilerle eski ve yeni seçimi karşılaştır. Her değişiklik için belirleyici nedeni göster. Bir normal uygulama güncellemesinden sonra aynı gün ve ertesi gün tekrar tara. Bir sistem güncellemesi doğal olarak geldiğinde önceki ve sonraki birincil ART durumlarını kontrol et. Güncelleme kurmaya zorlama.

**Geçiş testi** — Sürümü değişen paket sistem bakımına yanlışlıkla girmemeli. Koruma, termal sınır, şarj ve ölçümden gelen bekleme kararları kullanım kurallarından önce uygulanmalı. Eksik Shizuku verisi derlemeyi engellemeli. Yarım kalan bakım yalnızca uygun kalan paketleri tekrar sunmalı.

## 4. Tek uygulamada gerçek faydayı ölç

Önce doğal olarak verify durumunda bulunan, sık kullanılan ve güvenle kapatılabilen tek uygulamayı seç. Aday yoksa bekle. Yapay aday oluşturma. Önceki kullanım durumunu, sürümü, ART filtresini ve nedenini kaydet. Cihazı kullanıcıya haber vererek devral.

- Aynı uygulama sürümü, aynı açılış ekranı ve benzer termal koşullarda her faz için bir ısınma ve 10 geçerli soğuk açılış kullan. Filtreyi her fazda doğrula.
- Mevcut kurala göre B, hızlı olan A kontrolünden en az %8 ve 50 ms daha iyi olmalı. Kazanç en büyük faz IQR değerini aşmalı. Kontroller arasındaki sapma %25'i aşarsa sonuç belirsizdir. Gürültülü sonucu kazanç veya başarısızlık olarak kaydetme.
- TotalTime yalnızca açılış ölçüsüdür. Uygulamanın kullanılabilir hâle gelmesi için ayrı kanıt gerekirse aynı kullanıcı eylemini ölç. FPS veya genel telefon hızına dair çıkarım yapma.
- Kurulum profili olan uygulamada verify temelli A-B-A, mevcut profile göre ek kazancı kanıtlamaz. Orijinal profili değiştirmeden önce doğal başlangıç ölçümü al. Güvenilir geri dönüş sağlanamıyorsa yalnızca gözlemsel önce/sonra sonucu bildir. Ek fayda kanıtlanana kadar zorunlu profil yenilemeyi genişletme.

**Geçiş testi** — Aynı sürümde ikinci bağımsız ölçüm de kazancı desteklemeden genel eşik değiştirme. Son ART durumunu ve ekran süresini doğrula.

## 5. Kanıta göre ürün kararı ver

Önce küçük bir tarama farkı özeti ekle. Hangi paket neden aday oldu, neden listeden çıktı, ne kadar güvenilir kullanım verisi var ve derleme sonrası filtre değişti mi göster. Mevcut sonuç ekranını kullan. Sürekli çalışan servis ekleme.

Tarama hızını yalnızca eski ve yeni sürümleri aynı koşullarda karşılaştırarak değerlendir. Gerekirse paket, kullanım, Shizuku ve veritabanı sürelerini ayrı ölç. Korunan paketlerde gerçek kullanım ve ölçülebilir fırsat yoksa kapsamı genişletme. Root, Knox değişikliği, toplu zorla derleme ve otomatik yeniden başlatma kapsam dışı.

## 0.12.0 doğrulama kaydı

| Aşama | Doğrulama | Cihazda kalan |
| --- | --- | --- |
| Süre | Eski hesap aynı 144 saniyeyi 288 saniye saydı. Aynı girdide yeni hesap 144 saniye verdi. Güncelleme, gece yarısı, çakışma, kesinti ve aynı taramanın tekrarı sınandı. | A55 üzerinde beş oturum tek güne doğru yazıldı. |
| Test trafiği | 33 ve 39 açılışlık olay kayıtları adaylık üretmedi. Hedef dışı kullanım korundu. Android 17 yerel testinde yarım kalan kayıt kapandı. | Gerçek test öncesi ve sonrası günlük sayaçları karşılaştır. |
| Kararlar | Güncelleme günü, yeni sürüm, eksik erişim, korumalar, bekleme, atlama, süre aşımı ve kısmi bakım senaryoları test edildi. | İlk doğal uygulama ve sistem güncellemesinde yeniden doğrula. |
| Fayda ölçümü | Android 17 yerel testinde kabuk komutları taklit edildi. 33 başlatmalı A-B-A, 22 başlatmalı gözlem, iptal ve başlangıç filtresi uyuşmazlığında zaman aşımı ayarı geri geldi. Örnekler hız kazancını kanıtlamaz. | Uygun ve güvenle kapatılabilen bir hedefte iki bağımsız ölçüm bekleniyor. |
| Sonuç ekranı | Art arda iki tam taramada aday değişikliklerini, ART durumlarını ve karar nedenlerini karşılaştıran görünüm eklendi. Tarama sürelerine kayıt maliyeti de dahil. | İki tarama tamamlandı. Önceki sürümün kayıt süresi ölçüme dahil değildi. |

**Tekrar kontrol sırası** — Önce sürüm, imza ve Shizuku erişimini doğrula. Aynı koşullarda iki tarama çalıştır. Derleme yapmadan önce birincil filtreyi Android kayıtlarıyla karşılaştır. Yalnızca doğal adayda ölçüm yap. İlk ve son pil sıcaklığını, termal durumunu, uygulama sürümünü, ART durumunu ve ekran süresini kaydet. Kullanıcı ekranını geri getir. Sistem güncellemesini ya da aday çıkmasını zorlama.

### 1 Ocak 2027 · Galaxy A55 5G canlı kontrolü

SM-A556E üzerinde 0.11.0'dan 0.12.0'a (21) veri silmeden geçildi. İmza eşleşti. Veritabanı sürüm 5 bütünlük kontrolünü geçti. Önceki ölçüm ve ayarlar korundu. Telefonun ekran süresi 20 dakika olarak kaldı.

| Ölçüt | 0.11.0 | 0.12.0 ilk tarama | 0.12.0 tekrar |
| --- | ---: | ---: | ---: |
| Tarama süresi (ms) | 10941 | 4967 | 4986 |
| Okunan paket | 575 | 575 | 575 |
| Aday | 0 | 0 | 0 |

Yeni iki taramada 575 paketin ön plan süreleri, birincil filtreleri ve kararları aynı kaldı. Eski sürümle kıyaslandığında 91 süre farklıydı. Hiçbir aday kararı değişmedi. Önceki sürümün süre kapsamı ve önbellek koşulları farklı olabileceğinden buradan hız artışı çıkarılamaz.

- 502 ART filtresi ve nedeni Android dökümüyle eşleşti. Kalan 73 pakette iki tarafta da birincil kayıt yoktu.
- Daha önce iki güne yazılan örnek uygulamanın 144718 ms süresi tek günde ve beş giriş olarak kaydedildi.
- 465 korunan, 98 derlenmiş, 10 düşük kullanımlı ve 2 bekleyen paket vardı. Sistem bakımında bekleyen hedef yoktu.
- Gerçek cihazda doğal uygun hedef çıkmadı. A-B-A veya önce/sonra testi başlatılmadı. Yeni bir sistem güncellemesi de yaşanmadı. Dolayısıyla açılış kazancı ve gerçek sistem güncellemesi sonrası bakım henüz kanıtlanmış değil. Uygun hedef veya güncelleme geldiğinde yukarıdaki koşullu testler geçerlidir.
