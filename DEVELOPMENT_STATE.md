# Pekmen ONE geliştirme durumu

Ana plan [MASTER_ROADMAP.md](docs/MASTER_ROADMAP.md) dosyasında. Aktif geliştirme Faz 2 Öğrenme kapsamındadır. Widget ve Ayarlar yeniden tasarımı Faz 3'ün başına, Planner V3 aynı faza alındı. Sports & Health Faz 4'tedir. Gelişmiş Analytics Faz 5 ve Wear OS Faz 6'dır. Motor/Garage kapsam dışıdır.

## Faz 1 · V2.2 stabilizasyonu

- Android V2 geliştirme dalı. Faz 1'in son kaynak commit'i `fe6aee1`, başlangıç hotfix'i `3f5acd4`.
- APK doğrulaması birinci taraf DEX sınıflarını, imzayı ve SHA-256'yı kontrol ediyor. ADB smoke testi kurulmuş debug paketini beklenen APK ile eşleştirebiliyor. Python regresyonu 3/3 geçti.
- PostgreSQL 18.3 üzerinde iki boş sentetik veritabanında dokuz migration ve beş SQL testi geçti. Eski otomatik API grant'leriyle hata düzeltmeden önce yeniden üretildi. Test rolünde RLS'nin etkinliği ayrıca doğrulandı.
- Staging betiği bir yazma yapmadan önce iki ayrı hesabı doğruluyor. Çevrimdışı test geçti. Çıkışta bekleyen senkronizasyon değişiklikleri için TR/EN uyarısının iki Compose testi geçti.
- Recovery istemcisi v2'ye bağlı. Büyük istekler bölünüyor ve doğrulama hatasından sonra eşitleme yeniden denenebiliyor. JSON dışa aktarma Room okuma işlemi kullanıyor. Geri yükleme tercihleri tek DataStore yazımıyla uygulanıyor. Hatırlatıcı planlama hatası geri yükleme sonucunda ayrı bildirilir.
- Her iki eşitleme bayrağıyla Android derlemesi, testler, Lint, Detekt, lisans, manifest ve Gitleaks geçti. Her pakette 1.668 sınıf ve imza doğrulandı. Ana koşularda 121 test geçti. Yapılandırma şartlı `AccountGateLaunchTest` boş Supabase ayarlarıyla ayrı koşuda geçti.
- Yerel ortam PostgreSQL dinleme soketlerini açamadı. SQL testleri tek işlemli PostgreSQL kipinde çalıştı. Eşzamanlı `pgbench`, Supabase/PostgREST ve gerçek cihaz kabulü bekliyor.
- Uzak görev değişiklikleri hesap kapsamındaki Room akışından Android alarmlarına yansıyor (PO-SYNC-08). Silinen, taşınan ve kaldırılan alarmlar ile eski alarm teslimi otomatik testte doğrulandı.
- Anlık ve periyodik eşitleme işleri ayrı yönetiliyor. Kesilen çekme, Room'a kaydedilmiş cursor'dan devam ediyor. Çevrimdışı kuyruk, veritabanı yeniden açıldığında aynı hesapta kalıyor. Bu senaryoların yerel regresyonları geçti.
- Room 5, yedek tercihleri için bekleyen bir kayıt ekliyor. İlk tercih yazımı başarısızsa Room işlemi geri alınıyor. Room commit'inden sonraki kesintide tercihler yeniden uygulanıyor. Room geçişi, geri yükleme ve tekrar oynatma testleri geçti. Yedek dosyası formatı aynı.
- Hesap silmenin sunucu akışı için yeniden kimlik doğrulama ve saklama kararları (KAR-07) açık. Harici kabul maddeleri V2.3 geliştirmesini durdurmuyor.
- Bekleyen onaylar, gerçek cihazda yeni APK kurulumu, canlı Supabase migration ve GitHub push. Staging kabulü için izole hedef ve sentetik hesaplar gerekiyor.

## Faz 2 · V2.3 öğrenme

- Ders arşivleme ve geri alma tamamlandı. Arşivlenmiş ders yeni odağa kapalı, geçmişi ve içeriği korunuyor. Hesap izolasyonu, eşitleme kaydı, Türkçe geri alma ve Android kontrolleri geçti. Ana koşu 130 geçti, yapılandırmaya bağlı 1 atlandı. APK paketi 1.697 çalışma zamanı sınıfı ve imza doğrulamasından geçti.
- İsteğe bağlı Almanca şablonu A1–C2 hedefiyle altı çalışma konusu oluşturuyor. Konular mevcut beceri izleme denetimiyle seçilebiliyor. Hesap izolasyonu, kısmi yazımda rollback ve hedef seviyesi Compose testleri geçti.
- Öğrenme'den Planlayıcı'ya geçiş ders seçili yeni görev taslağını açıyor. Kullanıcı kaydettiğinde ders bağlantısı Room'da korunuyor. Compose/Room akışı dahil Android koşusunda 23 test geçti ve yapılandırmaya bağlı 1 test atlandı. Lint, Detekt, lisans, debug imzası ve 1.702 DEX sınıfı doğrulandı.
- Beceri özetinde seçili dönemden bağımsız toplam net odak ve son çalışma tarihi gösteriliyor. Room sorgusu hesap kapsamını ve etkin gün sınırını koruyor. Android/JVM paketinde 134 test geçti, yapılandırmaya bağlı 1 test atlandı. Lint, Detekt, lisans, debug imzası ve 1.708 DEX sınıfı doğrulandı. APK `CLOUD_ENABLED=true`, `SYNC_ENABLED=false` ile üretildi.
- Beceri özeti, seçilen dönemde her becerinin izlenen beceri süresindeki payını TR/EN olarak gösteriyor. Özet modülünün altı testi ve lint kontrolü geçti.
- Gerçek cihaz kabulü için `c8ccee3` kaynaklı doğrulanmış sync-on APK, `.gradle/pekmen-one-c8ccee3-sync-on-verified.apk`. `CLOUD_ENABLED=true`, `SYNC_ENABLED=true`. Yerel Supabase ve App Link değerleri korundu. Uygulama testlerinde 15 geçti, 1 atlandı. Lint, Detekt, lisans, manifest, Gitleaks, imza ve 1.708 DEX sınıfı kontrolü geçti. APK SHA-256 `9CD48226C336524BB32EF1F2FDA70790F00A1E5B1236266D8B80095899C8935C`. Cihaz ve hosted PostgREST kabulü ayrı izleniyor.
- Aktif sonraki iş kullanıcı tarafından değerlendirilen beceri yeterliliği ve günlük/haftalık beceri hedefleri. Ayrıntılı çalışma planları açık.
- Supabase production kurulumu kullanıcı tarafından yürütülüyor. Yeni sunucu migration dosyası `20261129000002_v22_hosted_writer_identity.sql`. Yerel hosted yetki modelinde eski recovery/push RPC'leri `42501` verdi, yeni zincirde iki yetki profilinde testler geçti. Canlıda uygulanması ve PostgREST kabulü bekliyor. Operatör doğrulaması `supabase/verify/hosted_writer_identity.sql` dosyasında. Room 4→5 geçişi Android'e ait.

## Görsel kabul bekleyen alanlar

| Alan | Durum |
| --- | --- |
| Odak, günlük ilerleme ve Planlayıcı widget'ları | Faz 3 yeniden tasarımı ve Samsung One UI üzerinde 2×2, 4×2, 4×4 kullanıcı görsel onayı bekliyor. Workout widget'ı Sports kapsamına bağlı. |
| Ayarlar | Faz 3 kategoriler, arama, eşitleme ve hesap onayı ekranlarının yeniden tasarımı ve kullanıcı görsel onayı bekliyor. |
| Planlayıcı | Faz 3 gün, hafta, ay, ajanda ve Kanban tasarımları, taşıma ve takvim akışları için kullanıcı görsel onayı bekliyor. |
| Odak, Öğrenme, Özet, hesap ve ilk kurulum | Ortak bileşen ve temel ekran görsel denetimi bekliyor. Sports ekranları modül açıldığında denetime katılır. |

Screenshot ve UI regresyon sonuçları kullanıcı görsel onayından ayrı kaydedilir. Gerçek cihaz kurulumu, canlı Supabase işlemleri ve GitHub push için kullanıcı onayı geçerlidir.
