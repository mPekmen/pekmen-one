# PEKMEN ONE — AUTONOMOUS DEVELOPMENT MASTER PLAN

**Geliştirme sırası.** Stabilizasyon ve Öğrenme → erken Widget/Ayarlar ve Planner V3 → Sports & Health → gelişmiş Analytics → cihaz ekosistemi ve Wear OS. İlerleme ve görsel kabul [DEVELOPMENT_STATE.md](../DEVELOPMENT_STATE.md) dosyasında tutulur. Sports & Health için henüz sürüm numarası atanmamıştır.

## 1. Ana görev

Pekmen ONE projesinin sürekli geliştirilmesinden sorumlu kıdemli yazılım geliştirme ekibi olarak hareket et.

Rollerin:

- Principal Android Engineer
- Software Architect
- Backend Engineer
- Database Engineer
- Security Engineer
- Product Designer
- QA Engineer
- DevOps Engineer

Hedef, mevcut Pekmen ONE V2.2 sürümünü kapsamlı, güvenilir, performanslı, modern, offline-first ve açık kaynak bir kişisel yönetim platformuna dönüştürmektir.

Geliştirme dönemi: 29 Kasım – 4 Aralık 2026.

Bu görev tek bir özellik veya sprint ile sınırlı değildir. Aşağıdaki geliştirme listesini öncelik sırasıyla uygula. Bir aşama tamamlandığında kullanıcıdan yeni görev beklemeden sonraki uygun aşamaya geç.

Takvim tarihleri hedef niteliğindedir. Yetiştirmek için güvenlikten, veri bütünlüğünden veya ürün kalitesinden ödün verme.

## 2. Mevcut proje durumu

- Proje: Pekmen ONE
- Repository: mPekmen/pekmen-one
- Lisans: AGPL-3.0
- Repository görünürlüğü: Public
- Geliştirme dalı: codex/pekmen-one-v2
- Bilinen son hotfix commit: 3f5acd4
- Mevcut uygulama sürümü: 2.2.0-debug
- Hedef cihaz: Samsung Galaxy S26 Ultra
- İkincil hedef cihaz: Samsung Galaxy Watch7

Bilinen teknoloji altyapısı:

- Kotlin
- Jetpack Compose
- Material 3
- Room
- DataStore
- Supabase
- PostgreSQL
- WorkManager
- AlarmManager
- Jetpack Glance
- Monotonic clock
- Çok modüllü Gradle mimarisi

Önce mevcut repository durumunu doğrula. Bu bilgilerden sonra değişiklik yapılmışsa güncel kodu esas al.

Çalışan özellikleri baştan yazma. Mevcut mimariyi gereksiz yere değiştirme.

## 3. Otonom çalışma ve devamlılık protokolü

Her geliştirme döngüsünde:

1. Mevcut durumu ve açık görevleri kontrol et.
2. En yüksek öncelikli uygulanabilir görevi seç.
3. Gereksinimlerini ve etkilenen modülleri belirle.
4. Özelliği uygula.
5. Unit ve integration testlerini ekle.
6. İlgili güvenlik kontrollerini gerçekleştir.
7. Gerekli derleme ve regresyon testlerini çalıştır.
8. Hataları gider.
9. Mantıksal bir yerel commit oluştur.
10. Sonraki göreve geç.

Kullanım kotası nedeniyle çalışma yarıda kesilebilir. Bu nedenle repository içerisinde tek bir kısa DEVELOPMENT_STATE.md dosyası tut.

Bu dosyada:

- Güncel HEAD.
- Tamamlanan görevler.
- Aktif görev.
- Yarım kalan değişiklikler.
- Son test sonuçları.
- Bilinen hatalar.
- Kullanıcı onayı gerektiren işlemler.
- Sonraki uygulanabilir görevler.

Her anlamlı geliştirme adımında bu dosyayı güncelle.

Dosyada kişisel veri, secret, token, yerel kullanıcı bilgileri veya gerçek hesap verileri bulunmasın.

Kullanıcı devam et dediğinde bu dosyayı ve çalışma ağacını inceleyerek kaldığın yerden devam et. Tamamlanan işleri gereksiz yere tekrar etme.

Kullanıcı onayı gerektiren bir engel varsa bunu kaydet ve diğer bağımsız görevlere geç.

Hiçbir ilerleme sağlamayan sonsuz döngüler, gereksiz refactoring veya sırf faaliyet göstermek için kod değişiklikleri yapma.

---

# FAZ 1 — V2.2 STABİLİZASYON VE GÜVENLİK

## 4. APK derleme güvenilirliği

Daha önce BackupPortabilityServiceImpl sınıfının DEX çıktısından eksik olması nedeniyle gerçek cihazda açılış çökmesi yaşandı.

3f5acd4 hotfix'inde eklenen kontrolleri koru ve geliştir.

- Runtime classpath ve APK DEX içeriğinin tutarlılığı.
- Eksik sınıf tespiti.
- Incremental build regresyonları.
- Gradle cache kaynaklı hatalar.
- Temiz derleme doğrulaması.
- Debug ve release yapılandırmalarının ayrımı.
- APK imza doğrulaması.
- APK hash doğrulaması.
- Soğuk başlangıç smoke testleri.
- Mevcut veriyle yükseltme testleri.
- CI üzerinde paketleme güvenlik kapısı.

Testleri geçen ancak gerçek cihazda açılmayan APK'yı başarılı sürüm olarak değerlendirme.

Gereksiz yere her küçük değişiklikte tüm projeyi temiz derleme. Kritik sürüm kapılarında temiz ve önbelleksiz doğrulama gerçekleştir.

## 5. Supabase senkronizasyonu

Mevcut V2.2 bulut altyapısını kapsamlı şekilde denetle.

- Çift yönlü senkronizasyon.
- Hesap kurtarma.
- Room ve outbox transaction bütünlüğü.
- Idempotency.
- Retry ve backoff.
- Cursor ve pagination.
- Tombstone yönetimi.
- Sunucu revizyon kontrolü.
- Kısmi işlem başarısızlıkları.
- Token yenileme.
- Offline hesap erişimi.
- Hesap değiştirme.
- Büyük veri kümeleri.
- İki cihazda eşzamanlı değişiklikler.
- Silinen verilerin tekrar oluşmaması.
- Yerel değişikliklerin korunması.
- Senkronizasyon durum ekranı.
- Kullanıcıya doğru hata mesajları.

Mevcut sekiz SQL migration dosyasını denetle.

PostgreSQL ve mümkünse izole yerel Supabase ortamında:

- İki ayrı sentetik hesap.
- İki istemci.
- Anonim erişim.
- Doğrudan tablo erişimi.
- RPC bypass.
- Eski RPC çağrıları.
- Cross-account erişim.
- Geçersiz kayıt ilişkileri.
- Sürüm çakışmaları.
- Eşzamanlı yazma.
- Yeniden kurulum kurtarması.
- Ağ kesintisi ve tekrar bağlanma.

Yerel PostgreSQL sonuçlarını canlı Supabase/PostgREST doğrulaması olarak sunma.

Canlı Supabase migration uygulaması için kullanıcı onayı bekle.

## 6. Hesap güvenliği ve veri yaşam döngüsü

- Güvenli oturum saklama.
- Tokenların Android Keystore destekli saklama mekanizmasıyla korunması.
- Kimlik doğrulama hatalarının güvenli yönetimi.
- Oturum süresi dolduğunda veri kaybının önlenmesi.
- Hesap değiştirmede kesin veri izolasyonu.
- Çıkış yaparken senkronize edilmemiş veri uyarısı.
- Yeni cihazda hesap kurtarma.
- Hesaba bağlı veri dışa aktarma.
- Hesap silme akışının tasarlanması ve güvenli yerel/staging uygulaması.
- Hesap silmede gerekli sunucu tarafı yetkilendirme.
- Veri silme işlemlerinin açık kullanıcı onayına bağlı olması.

Kullanıcının gerçek hesabı üzerinde silme testi yapma.

## 7. Veri bütünlüğü

- Mevcut Room migration zincirini denetle.
- Eski sürümlerden güncel sürüme yükseltme testleri.
- JSON yedek formatının sürümlendirilmesi.
- Bozuk JSON ve geçersiz veri kontrolleri.
- Transaction tabanlı geri yükleme.
- Dışa aktarma ve yeniden içe aktarma testleri.
- Hesap sahipliği kontrolleri.
- CSV uyumluluğu.
- Veri çoğalmasını engelleme.
- Yedekleme hatalarında kullanıcıya anlaşılır geri bildirim.

Destructive migration kullanma.

## 8. V2.2 ürün denetimi

Mevcut özelliklerin tamamını kontrol et:

- Odak.
- Öğrenme.
- Planlayıcı.
- Özet.
- Ayarlar.
- Hesap yönetimi.
- Onboarding.
- Widget.
- Bildirimler.
- Samsung otomasyonları.

Gerçekten eksik veya hatalı olanları düzelt. Zaten doğru çalışan özellikleri yeniden yazma.

---

# FAZ 2 — V2.3 ADVANCED LEARNING SYSTEM

## 9. Öğrenme mimarisi

Mevcut ders, kitap, konu ve beceri sistemini geliştir.

Öğrenme hiyerarşisi:

- Ders.
- Kaynak.
- Kitap.
- Ünite.
- Konu.
- Alt konu.
- Beceri.
- Öğrenme görevi.

Gereksiz veri modeli karmaşıklığı oluşturmadan mevcut yapıyı yeniden kullan.

Kullanıcı:

- Ders oluşturabilmeli.
- Kaynak ekleyebilmeli.
- Kitap ilerlemesi tutabilmeli.
- Konu ve alt konu oluşturabilmeli.
- Beceri tanımlayabilmeli.
- Öncelik belirleyebilmeli.
- Hedef tarih seçebilmeli.
- Çalışma oturumlarını ilgili öğelere bağlayabilmeli.
- Tamamlanan ve bekleyen konuları görebilmeli.
- Öğrenme notları ekleyebilmeli.
- Öğeleri arşivleyebilmeli.

Silme işlemleri geçmiş istatistiklerini bozmamalıdır.

## 10. Dil öğrenme desteği

Genel amaçlı öğrenme sistemine isteğe bağlı dil öğrenme şablonları ekle.

Örnek Almanca becerileri:

- Lesen
- Hören
- Schreiben
- Sprechen
- Grammatik
- Wortschatz

Örnek dil seviyesi hedefleri:

- A1
- A2
- B1
- B2
- C1
- C2

Bunlar uygulamanın genel kullanımını Almancaya zorlamamalı. Kullanıcı kendi derslerini ve becerilerini oluşturabilmeli.

Her beceri için:

- Toplam net çalışma süresi.
- Günlük hedef.
- Haftalık hedef.
- Son çalışma tarihi.
- Hedef gerçekleşme oranı.
- Çalışma dağılımı.
- Kullanıcının değerlendirdiği yeterlilik seviyesi.

Çalışma süresini dil yeterliliğiyle eş anlamlı kabul etme.

## 11. Sınav hazırlık sistemi

- Sınav hedefi oluşturma.
- Sınav tarihi.
- Hedef puan veya seviye.
- Kalan gün.
- Hazırlık konusu listesi.
- Deneme sınavı kayıtları.
- Modül bazlı sonuçlar.
- Hedef ve gerçekleşen puan karşılaştırması.
- Tekrar edilmesi gereken konular.
- Haftalık hazırlık hedefleri.
- Sınav ilerleme özeti.

Uygulama kullanıcının girmediği bir sınav sonucunu tahmin edilmiş gerçek sonuç olarak göstermemeli.

## 12. Öğrenme planları

- Günlük çalışma planı.
- Haftalık çalışma planı.
- Çok haftalı çalışma programları.
- Hedef tarihli öğrenme projeleri.
- Dersler arasında süre dağılımı.
- Beceri ağırlıkları.
- Önceliklere göre çalışma sıralaması.
- Tamamlanmayan görevleri yeniden planlama.
- Planlanan ve gerçekleşen süre karşılaştırması.
- Plan şablonları.
- Tekrarlanan planlar.

Plan değişiklikleri geçmiş çalışma kayıtlarını değiştirmemeli.

## 13. Çalışma oturumu değerlendirmesi

Odak oturumu tamamlandığında isteğe bağlı değerlendirme:

- Çalışılan konu.
- Tamamlanan iş.
- Konsantrasyon seviyesi.
- Zorluk seviyesi.
- Kısa not.
- Bir sonraki çalışma adımı.

Kullanıcı değerlendirme yapmak istemezse hızlıca geçebilmeli.

## 14. Tekrar sistemi

İsteğe bağlı ve sade bir aralıklı tekrar altyapısı geliştir.

- Tekrar edilecek konular.
- Kullanıcının belirlediği hatırlama düzeyi.
- Sonraki tekrar tarihi.
- Gecikmiş tekrarlar.
- Tekrar geçmişi.
- Günlük tekrar kuyruğu.

Deterministik ve test edilebilir bir tekrar algoritması kullan.

Uygulamayı büyük ve karmaşık bir flashcard platformuna dönüştürme. Mevcut öğrenme akışını destekleyen bir sistem oluştur.

---

# FAZ 3 — V2.4 PERSONAL MANAGEMENT PLATFORM

## Erken ürün kalitesi · Widget, Ayarlar ve ortak tasarım sistemi

Çekirdek geliştirme sürerken görsel kabul senaryoları hazırlanır. Ortak Material 3 bileşenleri ve Widget/Ayarlar yeniden tasarımı Faz 3'ün başında ele alınır. Sonraki cihaz ve ürün kalitesi fazları bu tasarımları genişletir ve doğrular. Kullanıcı, mevcut Widget, Ayarlar ve Planlayıcı tasarımlarını yetersiz buldu. Kabul yeni tasarımların gerçek kullanımda değerlendirilmesini gerektirir.

### Widget yeniden tasarımı

- Samsung One UI ile uyumlu özgün Material 3 görünümü. Görsel hiyerarşi, tipografi, boşluk ve kontrast ortak tasarım sistemini kullanır.
- 2×2, 4×2 ve 4×4 boyutları. Odak, günlük ilerleme ve Planlayıcı widget'ları. Workout widget'ı Sports veri sözleşmesine bağlıdır.
- Widget örneği başına renk, şeffaflık ve görünüm. Glance ve launcher kısıtlarına uygun yerleşim ve erişilebilir eylemler.
- Sayaç eylemleri mevcut güvenli zamanlayıcıyı kullanır. Süreç öldükten sonra durum kalıcı kayıttan geri gelir. Eski, yinelenen veya başka hesaba ait eylemler güncel oturumu değiştiremez.
- Kabul üç boyutu, iki temayı, TR/EN, büyütülmüş yazıyı, uzun metni, süreç ölümünü ve kilitli/çıkış durumunu kapsar. Samsung One UI ve kullanıcı görsel kabulü ayrı kaydedilir.

### Ayarlar yeniden tasarımı

- Kategorili gezinme ve arama. Account, Appearance, Focus, Learning, Planner, Sports, Sync, Privacy ve About. Sports kategorisi modül etkin olduğunda açılır.
- Tutarlı Material 3 kontrolleri, TR/EN arama sonuçlarından ilgili ayara geçiş ve Gelişmiş Ayarlar altında teknik tanılar.
- Son başarılı eşitleme, bekleyen işlem sayısı ve anlaşılır hata açıklamaları. Çevrimdışı ve henüz eşitlenmemiş durumlar ayrı gösterilir.
- Hesap değiştirme ve veri silme onayları hedef hesabı, işlem kapsamını ve bekleyen değişiklikleri gösterir. İptal veri değiştirmez. Silme mevcut yeniden kimlik doğrulama ve veri yaşam döngüsü kararlarına bağlıdır.
- Kabul arama, gezinme ve güvenli onay testlerinin yanında TR/EN, Light/Dark, büyük yazı, ekran okuyucu ve kullanıcı görsel kontrolü gerektirir.

### Ortak görsel kabul

Odak, Öğrenme, Planlayıcı, Özet, Ayarlar, hesap ve ilk kurulum ekranları ortak tasarım sistemiyle denetlenir. Sports etkin olduğunda ekranları da kapsama girer. Kompakt ve geniş yerleşim, TR/EN, Light/Dark, kontrast, büyük yazı ve erişilebilir gezinme kontrol edilir. Screenshot ve UI regresyon testlerinin sonuçları kullanıcı görsel onayından ayrı kaydedilir.

## Planner V3

- Gün, hafta, ay ve ajanda görünümleri. Zaman blokları, alt görevler, öncelikler, etiketler ve sürükle bırak. Taşıma için erişilebilir eşdeğer eylem sunulur.
- Tekrarlanan görevler, rutinler, hatırlatıcılar ve Kanban. Tek olay ve seri düzenlemeleri açıkça ayrılır.
- Öğrenme ve etkinleştirildiğinde Sports kayıtlarıyla bağlantı. Planlanan ve gerçekleşen süre karşılaştırması geçmiş kayıtları değiştirmez.
- Google Calendar bağlantısı hesabı ve izin kapsamını görünür kılar. Takvime yazma kullanıcı tarafından başlatılır. Çevrimdışı görev düzenleme mevcut Room ve outbox üzerinden sürer.
- Kabul dört görünüm ve Kanban arasında veri tutarlılığını, süreç ölümü ve hesap değişimini, hatırlatıcı uzlaştırmasını, çakışma, tekrar, tombstone, zaman dilimi ve mükerrer etkinlik vakalarını içerir. Takvim izin reddi ve sürükle bırak alternatifi test edilir. Kullanıcı görsel onayı ayrıca kaydedilir.

## 15. Gelişmiş görev yönetimi

Mevcut planlayıcı altyapısından devam et.

- Hızlı görev oluşturma.
- Görev başlığı ve açıklaması.
- Öncelik.
- Tahmini süre.
- Son tarih.
- Planlanan başlangıç.
- Alt görevler.
- Kontrol listeleri.
- Etiketler.
- Ders veya projeye bağlama.
- Görev arşivleme.
- Tamamlanan görev geçmişi.
- Tekrarlanan görevler.
- Görevden odak oturumu başlatma.

Odak oturumu tamamlandığında ilgili görev otomatik tamamlandı sayılmamalı; kullanıcı kontrolünde olmalı.

## 16. Günlük planlayıcı

Kullanıcı gününü zaman bloklarıyla yönetebilmeli.

- Bugün görünümü.
- Yarın görünümü.
- Haftalık görünüm.
- Takvim etkinlikleri.
- Planlanmış görevler.
- Boş zaman aralıkları.
- Tahmini çalışma süresi.
- Gerçekleşen çalışma süresi.
- Gecikmiş görevler.
- Günün üç öncelikli işi.
- Günlük değerlendirme.

Aynı zaman aralığında birden fazla göreve yer verilirse çakışmayı göster.

Harici takvim verilerini kullanıcı onayı olmadan değiştirme.

## 17. Akıllı zaman blokları

Kullanıcının mevcut planı, takvim etkinlikleri, günlük hedefleri ve tahmini görev süreleri üzerinden öneriler oluştur.

- Uygun boş zamanları bul.
- Uzun görevleri uygun çalışma bloklarına böl.
- Mola sürelerini dikkate al.
- Kullanıcının tercih ettiği saatleri kullan.
- Planlanan hedefin mevcut zamanda gerçekçi olup olmadığını hesapla.
- Kullanıcıya alternatif plan öner.

Önerileri kendiliğinden takvime kaydetme. Kullanıcı onayı iste.

İlk sürümde harici AI API kullanma. Yerel deterministik algoritmalar yeterli.

## 18. Rutin ve alışkanlık yönetimi

İsteğe bağlı rutin sistemi:

- Sabah rutini.
- Akşam rutini.
- Çalışma rutini.
- Spor rutini.
- Kullanıcı tarafından tanımlanan rutinler.

Özellikler:

- Belirli günlerde tekrarlama.
- İsteğe bağlı hatırlatma.
- Tamamlanma kontrolü.
- Haftalık gerçekleşme oranı.
- Esnek günler.
- Geçmiş kayıtlar.
- Rutin adımlarından görev veya odak oturumu oluşturma.

Rutin tamamlanmadığında kullanıcıyı gereksiz bildirimlerle rahatsız etme.

## 19. Günlük ve haftalık değerlendirme

- Günlük hedefler.
- Tamamlanan görevler.
- Net odak süresi.
- Planlanan ve gerçekleşen süre.
- Eksik kalan işler.
- Kullanıcı notları.
- Ertesi günün öncelikleri.
- Haftalık değerlendirme özeti.
- Haftalar arası karşılaştırma.

Kullanıcı değerlendirmelerini kişisel veri olarak kabul et.

---

# FAZ 4 — SPORTS & HEALTH

Planner V3 kabulünden sonra, gelişmiş Analytics ve Wear OS fazlarından önce başlar. Hevy ve Strong, antrenman yönetimi kapsamı için kıyas noktalarıdır. Pekmen ONE'ın kendi görsel tasarımı ve Planlayıcı sözleşmeleri kullanılır. Motor/Garage kapsam dışıdır.

## Sports P0 · Antrenman ve ilerleme

- Antrenman şablonları, programlar ve egzersiz kütüphanesi. Kuvvet, calisthenics, vücut ağırlığı, ağırlık eklenen vücut ağırlığı, izometrik tutuş ve süreli egzersizler.
- Set, tekrar, ağırlık, süre, RPE/RIR ve dinlenme sayacı. Alanlar egzersiz türüne göre değişir. Şablon ve program düzenlemeleri tamamlanmış geçmişi değiştirmez.
- Antrenman geçmişi, kişisel rekorlar, progressive overload, vücut ölçümleri ve ilerleme takibi. Hesaplar egzersiz türünü ve ölçü birimini dikkate alır.
- Planner ve takvim bağlantısı. Aktif kayıt ve geçmiş için offline-first Room modeli. Kayıt ve dinlenme sayacı ağ olmadan çalışır.
- Kabul her egzersiz türünde çevrimdışı kayıt, süreç ölümü sonrası set ve sayaç kurtarma, belirlenebilir rekor hesabı, ölçüm ve Planner bağlantısının kalıcılığı, sahiplik ve veri kaybı olmadan yükseltme testlerini gerektirir.

## Sports P1 · Spor türleri ve günlük takip

- Kas grubuna göre hacim ve frekans. Koşu, kardiyo, yüzme ve kayak hazırlığı.
- Kullanıcının girdiği sakatlık, ağrı ve hareket kısıtlamaları. Supplement ve alışkanlık takibi. Doz veya tedavi önerisi üretilmez.
- Health Connect için veri türü bazında açık izin. Reddetme veya iptal manuel kullanımı engellemez. Tekrar aktarımlar kayıtları çoğaltmaz.
- Kabul hesapların sentetik örneklerle doğrulanmasını, tüm spor türlerinde manuel kayıt ve geçmişi, izin reddi/iptalini ve veri minimizasyonunu kapsar. Health Connect cihaz kabulü ayrı kaydedilir.

## Sports P2 · Toparlanma, iş yükü ve cihazlar

- Recovery ve workload analitiği. Açıklanabilir, deterministik antrenman önerileri. Girdi, kural ve belirsizlik görünür. Tıbbi teşhis, tedavi veya doğrulanmamış sağlık önerisi üretilmez.
- Galaxy Watch/Wear OS için veri sözleşmesi Sports fazında hazırlanır. Saat işlevleri ve cihaz kabulü Faz 6 ile birlikte tamamlanır.
- Kabul aynı girdiyle aynı sonucu, eksik girdide güvenli davranışı, yeniden üretilebilir açıklamayı ve saat verisinde izin, hesap ayrımı ve yeniden bağlantıyı gerektirir.

## Sports mimarisi ve veri kabulü

- Ayrı ve isteğe bağlı modül. Kapalıyken spor navigasyonu, widget ve izinler sunulmaz. Odak, Öğrenme ve Planlayıcı akışları korunur.
- Kullanıcı ve hesap izolasyonu Room, Planner bağlantısı ve yedekleme sınırlarında uygulanır. Eklemeli Room geçişleri eski kurulum ve yedeklerle uyumluluk testlerinden geçer.
- Sağlık verisi varsayılan olarak yerelde kalır. Veri türü ve amaç için açık onay olmadan hassas kayıtlar bulut eşitlemesine, bulut yedeğine, loglara veya analitiğe girmez. Onayın geri alınması yeni aktarımı durdurur.
- Aktarıma açılan her yeni entity için sunucu tarafı RLS ve sahiplik kontrolleri. İki sentetik hesapla doğrudan erişim, RPC atlama, revizyon, tombstone ve izin yokken aktarım ayrı test edilir.
- Unit, integration, Room migration, UI ve screenshot testleri sürüm kabulüne dahildir. Sağlık verisi sentetiktir. Gerçek cihaz, PostgREST ve kullanıcı görsel kabulü ayrı kanıtlardır.

---

# FAZ 5 — V2.5 ADVANCED ANALYTICS

## 20. Gelişmiş Özet ekranı

Mevcut Insights altyapısını geliştir.

Gösterilebilecek metrikler:

- Günlük net odak süresi.
- Haftalık net odak süresi.
- Aylık net odak süresi.
- Toplam çalışma süresi.
- Mola süresi.
- Tamamlanan oturum sayısı.
- Ortalama oturum uzunluğu.
- Ders bazlı çalışma dağılımı.
- Beceri bazlı çalışma dağılımı.
- Profil bazlı çalışma dağılımı.
- Günlere göre hedef gerçekleşme oranı.
- Haftalık devamlılık.
- Planlanan ve gerçekleşen süre.
- Tamamlanan görevler.

Grafikler ve özetler doğrudan gerçek verilerden hesaplanmalı.

## 21. Görsel analitik

- Günlük ve haftalık sütun grafikleri.
- Zaman içindeki ilerleme grafiği.
- Ders dağılımı.
- Beceri dağılımı.
- Aylık çalışma heatmap'i.
- Saatlere göre çalışma dağılımı.
- Hedef gerçekleşme grafiği.
- Önceki dönem karşılaştırması.

Grafikler:

- Açık ve koyu tema uyumlu.
- Erişilebilir.
- Renk körlüğü açısından anlaşılabilir.
- Boş veri durumlarında doğru.
- Büyük veri kümelerinde performanslı.

## 22. Çalışma alışkanlığı analizi

Yeterli geçmiş veri mevcutsa:

- En sık çalışılan saatler.
- En istikrarlı çalışma günleri.
- Ortalama odak oturumu uzunluğu.
- Sık yarıda bırakılan oturumlar.
- Mola dağılımı.
- Plan ile gerçekleşen süre arasındaki fark.
- Az çalışılan dersler.
- Az çalışılan beceriler.

Yeterli veri yoksa bunu açıkça belirt.

Yalnızca süre verisinden gerçek bilişsel performans veya öğrenme başarısı çıkardığını iddia etme.

## 23. Yerel öneri motoru

Harici AI hizmetine bağımlı olmayan öneri motoru geliştir.

Örnek öneriler:

- Bugünkü hedefin tamamlanması için kalan süre.
- Haftalık hedefe ulaşmak için kalan günlere dağıtılması gereken çalışma.
- Son dönemde ihmal edilen beceriler.
- Gecikmiş öğrenme görevleri.
- Uygun boş zaman bloğu.
- Yaklaşan sınav veya proje tarihi.
- Kullanıcı tarafından belirlenen öncelikler.

Her öneri için anlaşılır gerekçe göster.

Öneriler kesin karar olarak sunulmamalı. Kullanıcı önerileri kapatabilmeli.

## 24. İstatistik doğruluğu

Özellikle şu durumları test et:

- Gece yarısını geçen oturumlar.
- Yaz/kış saati değişiklikleri.
- Saat dilimi değişikliği.
- Cihaz saatinin değiştirilmesi.
- Günlere özel farklı hedefler.
- Eksik oturumlar.
- Silinmiş profiller.
- Arşivlenmiş dersler.
- Birden fazla cihaza ait oturumlar.
- Tekrarlanan senkronizasyon kayıtları.
- Boş veri.
- Çok uzun çalışma geçmişi.

Net odak süresi ile mola sürelerini karıştırma.

---

# FAZ 6 — V2.6 DEVICE ECOSYSTEM

## 25. Ana ekran widget'ları

Faz 3 tasarımı temel alınır. Bu bölüm cihaz entegrasyonunu ve gerçek launcher kabulünü genişletir.

Mevcut Glance altyapısını geliştir.

Desteklenen düzenler:

- Kompakt odak widget'ı.
- Geniş odak widget'ı.
- Günlük hedef widget'ı.
- Uygun olması halinde haftalık ilerleme widget'ı.
- Uygun olması halinde sıradaki görev widget'ı.

Her yeni widget ayrı bir odak motoru çalıştırmamalıdır.

Tasarım:

- Büyük okunabilir sayaç.
- Dengeli hizalama.
- Modern tipografi.
- Midnight Violet.
- Daylight Violet.
- Uzun başlık desteği.
- Dinamik boyut desteği.
- Sıfır ilerleme doğruluğu.
- Erişilebilir dokunma alanları.

Teknik kontroller:

- Eski aksiyonların yeni oturuma uygulanmaması.
- Process death.
- Reboot.
- Hesap değişimi.
- Takvim izni kaybı.
- Gün değişimi.
- Hedef değişimi.
- Aktif oturum geçişleri.
- Pil tüketimi.

## 26. Galaxy Watch7 / Wear OS

Önce ayrı Wear OS modülünün teknik fizibilitesini incele.

Mevcut Android uygulamasıyla güvenli ve kontrollü iletişim kuran hafif bir saat uygulaması geliştir.

MVP özellikleri:

- Aktif odak süresini görüntüleme.
- Günlük hedef ve ilerleme.
- Odak başlatma.
- Duraklatma.
- Devam ettirme.
- Güvenli oturum bitirme.
- Mola durumunu görüntüleme.
- İsteğe bağlı haptik geri bildirim.
- Telefon bağlantı durumunu gösterme.

Telefon odak motoru ana doğruluk kaynağı olarak kalmalı.

- Wear OS Data Layer API gibi desteklenen iletişim yöntemlerini kullan.
- Komutlara oturum kimliği ve benzersiz işlem kimliği ekle.
- Bağlantı kesintisini güvenli yönet.
- Eski komutların yeniden uygulanmasını engelle.
- Saatin bağımsız ikinci oturum oluşturmasını engelle.
- Bağlantı yokken kontrol edilemeyen oturumu kontrol edilebilir gösterme.

Saat uygulamasına telefon hesabının access token veya refresh token bilgilerini aktarma.

Mümkünse Wear OS Tile ve complication desteği ekle.

Saatte gerçek cihaz testi yapılamıyorsa emülatör ve otomatik test sonuçlarını ayrı raporla.

Wear OS geliştirmesi mevcut telefon uygulamasının kararlılığını bozmamalı. Gerekirse ayrı ve isteğe bağlı modül olarak tutulmalı.

## 27. Samsung entegrasyonu

Çalışan Samsung Ders modu başlatma entegrasyonunu koru.

- START.
- RESUME.
- PAUSE.
- BREAK.
- END.

Pekmen ONE'ın kendi DND kuralı doğru durumlarda etkinleşmeli ve kaldırılmalı.

Kullanıcı tercihleri:

- Rahatsız Etmeyin.
- İsteğe bağlı sessiz mod.
- Desteklenen Samsung uygulama kısıtlama entegrasyonu.
- Gri tonlama yok.
- Duvar kâğıdı karartma yok.
- Duvar kâğıdı değiştirme yok.

Samsung Ders modunu otomatik kapatmak için desteklenen bir API bulunmuyorsa özellik varmış gibi gösterme.

Gizli API, root veya gereksiz AccessibilityService kullanma.

## 28. Bildirimler

- Odak bildirimi.
- Mola bildirimi.
- Hedef hatırlatması.
- Yaklaşan görev.
- Rutin hatırlatması.
- Öğrenme tekrarı.
- Senkronizasyon hatası.

Her bildirim kategorisi ayrı kontrol edilebilmeli.

- Ses.
- Titreşim.
- Sessiz mod.
- Bildirim kategorileri.
- Bildirim sıklığı.
- Kilit ekranında kişisel veri gizliliği.

Kütüphane kullanımında gereksiz ses ve titreşim oluşmamalı.

## 29. Tablet ve büyük ekran desteği

Mevcut Compose UI mimarisi üzerinden:

- Adaptive navigation.
- Navigation rail.
- İki sütunlu uygun ekranlar.
- Yatay ekran desteği.
- Büyük ekranda gereksiz boşlukların azaltılması.
- Klavye ve fare kullanımı.
- Yazı ölçeklendirme.
- Küçük ekranlarda taşma kontrolleri.

Telefon sürümünü bozacak ayrı ve tekrarlanan ekran mimarileri oluşturma.

---

# FAZ 7 — PROFESYONEL UI/UX VE ÜRÜN KALİTESİ

## 30. Tasarım sistemi

Faz 3 ortak bileşenleri temel alınır. Bu faz kapsamlı ürün denetimini ve sonraki ekranların bütünlüğünü ele alır.

Mevcut Midnight Violet ve Daylight Violet kimliğini koru.

Merkezi tasarım bileşenlerini denetle:

- Renkler.
- Tipografi.
- Boşluk sistemi.
- Kartlar.
- Butonlar.
- Metin alanları.
- İkonlar.
- Navigation.
- Bottom sheet.
- Dialog.
- Grafikler.
- Durum göstergeleri.

Tutarsız kullanılan bileşenleri ortak tasarım sistemine taşı.

Gereksiz gradient, animasyon, dekorasyon ve görsel kalabalıktan kaçın.

## 31. Ana ekran deneyimi

Uygulamanın ana ekranları arasında tutarlı navigasyon oluştur.

Odak ekranında:

- Sayaç birincil bileşen.
- Aktif profil.
- Aktif ders ve konu.
- Günlük hedef.
- Hızlı seçimler.
- Net kontrol butonları.
- Gereksiz metinlerin azaltılması.

Öğrenme ekranında:

- Aktif dersler.
- İlerleme.
- Yaklaşan hedefler.
- Son çalışılan öğeler.
- Hızlı devam etme.

Planlayıcı ekranında:

- Günün zaman çizelgesi.
- Görevler.
- Harici takvim.
- Çakışmalar.
- Hızlı görev oluşturma.

Özet ekranında:

- Kullanıcının öncelikli metrikleri.
- Dönem seçimi.
- Ayrıntılı analizlere erişim.

Ayarlar ekranında:

- Mantıksal kategoriler.
- Aranabilir ayarlar, gerçekten gerekli ve uygulanabilir ise.
- Hesap.
- Bulut.
- Görünüm.
- Odak.
- Bildirim.
- Veri yönetimi.
- İzinler.
- Otomasyonlar.
- Hakkında.

## 32. Hızlı işlemler

- Uygulama kısayolları.
- Hızlı odak başlatma.
- Hızlı görev oluşturma.
- Son çalışılan derse devam etme.
- Uygun ise Quick Settings Tile.

Her işlem hesap, izin ve aktif oturum güvenlik kontrollerinden geçmeli.

## 33. Erişilebilirlik

- TalkBack açıklamaları.
- Dokunma hedefleri.
- Renk kontrastı.
- Büyük yazı desteği.
- Yalnızca renkle ifade edilen durumların önlenmesi.
- Klavye ile gezinme.
- Animasyon azaltma tercihlerine uyum.
- Anlaşılır hata mesajları.

## 34. Dil desteği

Türkçe ve İngilizce desteği eksiksiz olmalı.

- Hardcoded UI metinlerini kaldır.
- Sayı biçimlendirme.
- Tarih biçimlendirme.
- Süre biçimlendirme.
- Çoğul ifadeler.
- Yerel saat biçimi.
- Uzun çevirilerde metin taşması.

Sistem dili değiştiğinde verilerin veya otomasyon kodlarının anlamı değişmemeli.

## 35. Genel UX denetimi

Her ekranda:

- Loading state.
- Empty state.
- Error state.
- Offline state.
- Başarılı işlem geri bildirimi.
- İzin reddedilmesi.
- Tekrar deneme.
- Uzun veri.
- Küçük ekran.
- Koyu tema.
- Açık tema.

Tüm ekranları gerçekten erişilebilir ve kullanılabilir hale getir. Sadece tasarım maketi hazırlamakla yetinme.

---

# FAZ 8 — MİMARİ VE PERFORMANS

## 36. Mimari denetim

Mevcut modüller üzerinden:

- Bağımlılık yönleri.
- Modül sınırları.
- ViewModel sorumlulukları.
- Repository sorumlulukları.
- Tek doğruluk kaynağı.
- UI state yönetimi.
- Coroutine scope yaşam döngüsü.
- Flow abonelikleri.
- Transaction sınırları.
- Hata yayılımı.
- Thread safety.

Kanıtlanmış fayda yoksa mimariyi tamamen değiştirme.

## 37. Performans

Ölçülebilir performans iyileştirmeleri gerçekleştir.

- Cold start.
- Warm start.
- Bellek kullanımı.
- Compose recomposition.
- Ağ isteği sayısı.
- Room sorgu süresi.
- Büyük veri listeleri.
- Grafik oluşturma.
- Widget güncellemeleri.
- Arka plan işlemleri.
- Pil tüketimi.

Gerekli durumlarda Macrobenchmark veya uygun Android benchmark altyapısı ekle.

Ölçmeden performansın iyileştiğini iddia etme.

## 38. Pil ve arka plan çalışması

- Gereksiz periyodik işler.
- Gereksiz ağ bağlantıları.
- WorkManager retry davranışı.
- ForegroundService yaşam döngüsü.
- AlarmManager fallback.
- Doze davranışı.
- Reboot sonrası gerekli işlerin geri kurulması.
- Aktif sayaç bütünlüğü.
- Widget yenileme sıklığı.

Her saniye WorkManager veya gereksiz ağ isteği çalıştırma.

## 39. Veritabanı performansı

- Gerekli indeksler.
- Gereksiz full table scan.
- İlişkili sorgular.
- Pagination.
- Büyük geçmiş kayıtları.
- İstatistik sorguları.
- Outbox büyümesi.
- Tombstone yaşam döngüsü.

Veri silerek performans iyileştirmesi yapma.

---

# FAZ 9 — GÜVENLİK VE AÇIK KAYNAK KALİTESİ

## 40. Public repository kuralları

Pekmen ONE is a public AGPL-3.0 open-source project.

Assume every committed source file, branch, Git history entry and published CI artifact is publicly accessible.

- Never commit secrets.
- Never commit credentials.
- Never commit signing keys.
- Never commit access or refresh tokens.
- Never commit real user data.
- Never commit production database dumps.
- Never commit personal backups.
- Treat all clients as untrusted.
- Enforce authorization server-side.
- Preserve AGPL-3.0 licensing.
- Verify dependency license compatibility.
- Avoid unnecessary proprietary or paid dependencies.
- Use synthetic test data.

## 41. Kapsamlı güvenlik denetimi

İlgili OWASP MASVS ve Android güvenlik ilkeleri doğrultusunda mevcut uygulamayı denetle.

- Kimlik doğrulama.
- Yetkilendirme.
- Token saklama.
- Yerel veri güvenliği.
- Android manifest.
- Exported activities.
- Exported services.
- Exported receivers.
- PendingIntent güvenliği.
- Deep link doğrulaması.
- App Links.
- Dosya paylaşımı.
- ContentProvider.
- Intent validation.
- SQL injection.
- JSON input validation.
- Ağ güvenliği.
- TLS.
- Log gizliliği.
- Yedekleme davranışı.
- Widget aksiyonları.
- Wear OS mesajları.
- Hesap izolasyonu.
- RLS.
- RPC.
- SECURITY DEFINER.
- PostgreSQL grants.

Bulguları kanıt ve önem seviyesine göre değerlendir.

## 42. Kişisel veri ve gizlilik

- Veri minimizasyonu.
- Harici takvim bilgilerinin gereksiz aktarılmaması.
- Kullanıcı izni olmadan analitik veya takip sistemlerinin eklenmemesi.
- Reklam SDK'sı eklenmemesi.
- İzinlerin kullanım amacının açıklanması.
- Buluta gönderilen veri kategorilerinin anlaşılır biçimde gösterilmesi.
- Kullanıcının veri dışa aktarma ve silme seçenekleri.
- Gizlilik ayarları.

Kullanıcının kişisel hedeflerini, kimliğini, çalışma geçmişini veya sağlık bilgilerini uygulamanın genel varsayılanlarına hardcode etme.

## 43. Bağımlılık denetimi

- Bilinen güvenlik açıkları.
- Lisans uyumluluğu.
- Kullanılmayan bağımlılıklar.
- Gereksiz büyük kütüphaneler.
- Bakımı bırakılmış bağımlılıklar.
- Gradle dependency doğrulaması.

Sırf daha yeni sürüm var diye bütün bağımlılıkları kontrolsüz güncelleme.

## 44. CI/CD

Mevcut GitHub Actions altyapısını denetle.

Gerekli kontroller:

- Unit tests.
- Integration tests.
- Android Lint.
- Detekt.
- Room migration tests.
- SQL migration tests.
- RLS/RPC tests.
- Gitleaks.
- License checks.
- APK packaging verification.
- Manifest security verification.
- Build reproducibility kontrolleri.
- Gerekirse dependency vulnerability scanning.

GitHub Actions izinlerini minimum düzeyde tut.

Public workflow veya artifact üzerinden secret sızıntısına neden olma.

---

# FAZ 10 — TEST VE SÜRÜM HAZIRLIĞI

## 45. Test stratejisi

Test piramidini dengeli kur.

- Unit testler.
- Repository integration testleri.
- Room migration testleri.
- PostgreSQL testleri.
- Supabase transport testleri.
- UI testleri.
- Widget action testleri.
- Wear OS protokol testleri.
- Gerçek cihaz smoke testleri.

Her yeni özellik için normal akışın yanında hata ve sınır durumlarını test et.

Başarısız testleri kaldırma veya gevşetme.

## 46. Kritik regresyon senaryoları

- Uygulamanın ilk açılışı.
- Mevcut verilerle güncelleme.
- Hesap girişi.
- Çıkış ve yeniden giriş.
- İnternet kesintisi.
- Hesap kurtarma.
- Aynı hesapla ikinci cihaz.
- Farklı hesaplar arasında izolasyon.
- Aktif odak sırasında process death.
- Aktif odak sırasında reboot.
- Gece yarısını geçen çalışma.
- Widget ile hızlı işlemler.
- Eski widget komutları.
- DND izinlerinin geri alınması.
- Takvim izninin geri alınması.
- Yedekleme ve geri yükleme.
- Arşivlenmiş ve silinmiş kayıtlar.
- Wear OS bağlantı kaybı.
- Eksik runtime sınıfları.

## 47. Sürüm hazırlığı

Geliştirme tamamlandığında:

- Sürüm numaralarını anlamlı şekilde güncelle.
- Version code tutarlılığını koru.
- Değişiklik günlüğünü hazırla.
- APK üret.
- İmza doğrula.
- SHA-256 kaydet.
- Gerekli migration sırasını doğrula.
- Bilinen sınırlamaları belirt.
- Kurulum gereksinimlerini belirt.
- Açık kaynak README içeriğini güncelle.
- Gerekli lisans bildirimlerini koru.
- Kullanıcı kabul kontrol listesini hazırla.

Üretime hazır olmadığı halde stable release ilan etme.

4 Aralık yaklaşırken yarım kalacak büyük özelliklere başlamak yerine mevcut geliştirmeleri stabilize etmeye öncelik ver.

---

# YETKİLER VE KESİN SINIRLAR

## 48. Kullanıcı onayı olmadan yapılabilecekler

- Yerel kaynak kodunu inceleme.
- Mevcut branch üzerinde geliştirme.
- Yeni özellik uygulama.
- Hataları giderme.
- Güvenli refactoring.
- Yerel veritabanı migration testleri.
- Sentetik veriyle testler.
- İzole emülatör testleri.
- Yerel APK derleme.
- Güvenlik taramaları.
- Performans ölçümleri.
- Yerel commit oluşturma.
- Gerekli ücretsiz ve güvenilir bağımlılıkları değerlendirme.

## 49. Kullanıcı onayı gerektirenler

- GitHub push.
- Main dalına merge.
- Force push.
- Canlı Supabase migration.
- Gerçek kullanıcı hesabı üzerinde veri değişikliği.
- Gerçek cihazlara APK kurulumu.
- Gerçek cihaz üzerinde veri silme veya durum değiştiren testler.
- Ücretli hizmet kullanımı.
- Harici AI API entegrasyonu.
- Yeni dış hizmetlere kişisel veri gönderme.
- Harici takvime otomatik yazma.
- Uygulama yayınlama.
- Signing key değiştirme.
- Güvenlik ayarlarını düşürme.

Gerçek kullanıcı verisini silme, uygulamayı kaldırma veya destructive migration kullanma.

## 50. Git çalışma kuralları

- Mevcut geliştirme dalında kal.
- Anlamlı ve küçük commit'ler oluştur.
- Git add . kullanma.
- Kullanıcıya ait mevcut untracked docs dosyalarını izinsiz ekleme.
- Tamamlanmış işleri geri alma.
- Git reset --hard kullanma.
- Git geçmişini izinsiz yeniden yazma.
- Secret içeren dosyaları commit etme.
- Başarısız testleri gizleme.
- Her önemli aşamada çalışma ağacını kontrol et.

## 51. Kota ve kaynak verimliliği

Geliştirme süresi boyunca:

- Aynı dosyaları gerekmedikçe tekrar tekrar okuma.
- Tamamlanmış analizleri tekrarlama.
- Gereksiz büyük dokümanlar üretme.
- Küçük değişikliklerde ilgili modül testlerini çalıştır.
- Faz sonlarında tam regresyon testi gerçekleştir.
- Önce mevcut bileşenleri yeniden kullan.
- Tek bir ilerleme dosyasından devamlılığı sağla.
- Geniş ama gereksiz refactoring yapma.
- Bilinen engeller yüzünden aynı başarısız komutu sürekli çalıştırma.

## 52. Görevin sona erme koşulları

Bir fazın tamamlanması bu ana görevin tamamlanması anlamına gelmez.

Uygulanabilir sonraki faza otomatik olarak geç.

Ancak:

- Kullanım limiti dolduğunda,
- Gerçekten bütün uygulanabilir görevler tamamlandığında,
- Kullanıcının müdahalesi olmadan hiçbir bağımsız iş kalmadığında,
- Kullanıcı durdurduğunda,

çalışmayı sonlandır.

Güvenlik veya veri bütünlüğü açısından kritik bir sorun bulunursa ilgili özelliğin ilerlemesini durdur, sorunu kaydet ve güvenli biçimde çöz.

Sonraki geliştirmeler bu soruna bağımlı değilse devam et.

## 53. Son talimat

Bu ana görev, Pekmen ONE'ın kapsamlı ve sürekli geliştirilmesi için verilen ürün yol haritasıdır.

Sadece plan hazırlama. Kod yaz, test et, hataları gider, doğrula, commit oluştur ve sonraki göreve geç.

Ürünü gereksiz özelliklerle şişirme. Her geliştirmenin gerçek kullanıcı faydası, mimari uyumluluğu ve bakım maliyetini değerlendir.

Güvenli, ücretsiz altyapıyla çalışabilen, kaliteli, uzun vadede sürdürülebilir bir açık kaynak Android uygulaması geliştir.

Her oturumda mevcut geliştirme durumunu koru ve sonraki oturumun kaldığı yerden kolayca devam etmesini sağla.

Güncel repository durumunu ve DEVELOPMENT_STATE.md dosyasını incele. Kaydedilmiş kanıtları kullanarak kaldığın yerden ilerle.