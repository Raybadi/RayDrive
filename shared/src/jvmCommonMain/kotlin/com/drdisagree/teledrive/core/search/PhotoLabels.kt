package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.data.local.dao.PhotoInsightDao
import com.drdisagree.teledrive.data.local.entity.PhotoLabelEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.DriveFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

/** Keeps what was seen in photos under words people search with, in English and Indonesian. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoLabels(private val dao: PhotoInsightDao, private val activeChannel: ActiveChannel) {

    fun observeCount(): Flow<Int> = activeChannel.observe().flatMapLatest(dao::observeLabelledCount)

    suspend fun unread(limit: Int, skip: List<String>): List<DriveFile> =
        dao.unlabelled(activeChannel.id(), limit, skip).map { it.toDomain() }

    /** An empty list is stored too, so the photo is not looked at again. */
    suspend fun save(fileId: String, labels: List<String>) =
        dao.upsert(PhotoLabelEntity(fileId, pack(labels), System.currentTimeMillis()))

    suspend fun clear() = dao.clearLabels()

    companion object {

        internal fun pack(labels: List<String>): String {
            val words = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
                .flatMap { listOf(it) + WORDS[it].orEmpty() }.distinct()
            return if (words.isEmpty()) "" else words.joinToString("|", "|", "|")
        }

        /** Other words for the names the recognizer uses; those are English and sometimes very exact. */
        private val WORDS: Map<String, List<String>> = """
            cat=kucing; himalayan=cat,kucing; ragdoll=cat,kucing; sphynx=cat,kucing; pixie-bob=cat,kucing
            dog=anjing; basset hound=dog,anjing; cairn terrier=dog,anjing; dalmatian=dog,anjing; shetland sheepdog=dog,anjing; shikoku=dog,anjing; cavalier=dog,anjing
            animal=hewan,binatang; pet=hewan peliharaan; bird=burung; waterfowl=burung air,bebek; duck=bebek; penguin=pinguin; horse=kuda; bridle=kuda; rein=kuda; rodeo=kuda; cattle=sapi; bull=banteng,sapi; herd=kawanan
            bear=beruang; monkey=monyet; primate=monyet; gerbil=hamster; crocodile=buaya; turtle=kura-kura,penyu; dinosaur=dinosaurus; seal=anjing laut; pomacentridae=fish,ikan; aquarium=akuarium,ikan; reef=terumbu karang; shell=kerang
            insect=serangga; pest=serangga; larva=ulat; butterfly=kupu-kupu; wing=sayap; fur=bulu; horn=tanduk; cage=kandang; zoo=kebun binatang; safari=safari; farm=peternakan,pertanian; ranch=peternakan; barn=lumbung
            flower=bunga; petal=bunga,kelopak; flora=tanaman,bunga; plant=tanaman,tumbuhan; flowerpot=pot bunga; branch=ranting,dahan; twig=ranting; forest=hutan; jungle=hutan; garden=taman,kebun; park=taman; field=lapangan,ladang; prairie=padang rumput; soil=tanah; rock=batu; sand=pasir; swamp=rawa; wreath=karangan bunga
            beach=pantai; sky=langit; mountain=gunung; cliff=tebing; canyon=ngarai; volcano=gunung berapi; lake=danau; river=sungai; waterfall=air terjun; dam=bendungan; dune=bukit pasir; desert=gurun; cave=gua; caving=gua; glacier=gletser; iceberg=gunung es; ice=es; icicle=es; underwater=bawah laut
            sunset=matahari terbenam,senja; fog=kabut; storm=badai; lightning=petir; rainbow=pelangi; aurora=aurora; moon=bulan; star=bintang; space=luar angkasa; nebula=nebula; comet=komet; fire=api; bonfire=api unggun; fireworks=kembang api; sparkler=kembang api
            food=makanan; cuisine=masakan; meal=makanan; eating=makan; fast food=makanan cepat saji; lunch=makan siang; supper=makan malam; bento=bekal; pizza=pizza; pie=pai; cake=kue; icing=kue; cookie=kue kering; bread=roti; fruit=buah; vegetable=sayur; couscous=makanan; cheeseburger=burger; hot dog=hotdog; sushi=sushi; pho=mi kuah; pasteles=makanan; gelato=es krim; picnic=piknik
            juice=jus; cola=soda; coffee=kopi; cappuccino=kopi; alcohol=minuman; wine=anggur; bar=bar; cup=cangkir; saucer=piring kecil; tableware=peralatan makan; cutlery=sendok garpu; cookware and bakeware=peralatan masak; menu=menu
            car=mobil; vehicle=kendaraan; van=mobil van; bumper=mobil; windshield=kaca mobil; odometer=speedometer; wheel=roda; tire=ban; motorcycle=motor,sepeda motor; bicycle=sepeda; cycling=bersepeda,sepeda; unicycle=sepeda roda satu; bus=bus; train=kereta; track=rel,lintasan; tractor=traktor; rickshaw=becak; wheelbarrow=gerobak; road=jalan; asphalt=aspal,jalan; racing=balapan; race=lomba,balapan
            airplane=pesawat; airliner=pesawat; aircraft=pesawat; aviation=pesawat; aerospace engineering=pesawat; helicopter=helikopter; rocket=roket
            boat=perahu,kapal; skiff=perahu; canoe=kano,perahu; kayak=kayak,perahu; rowing=mendayung; rafting=arung jeram; sailboat=perahu layar; clipper=kapal layar; brig=kapal layar; frigate=kapal; speedboat=perahu motor; submarine=kapal selam; shipwreck=kapal karam; pier=dermaga
            building=bangunan,gedung; skyscraper=gedung tinggi; skyline=pemandangan kota; infrastructure=infrastruktur; construction=konstruksi,bangunan; factory=pabrik; bridge=jembatan; tower=menara; lighthouse=mercusuar; castle=istana,kastil; palace=istana; monument=monumen,tugu; ruins=reruntuhan; church=gereja; cathedral=gereja,katedral; mosque=masjid; temple=candi,kuil; stadium=stadion; museum=museum; school=sekolah; class=kelas; nightclub=klub malam; casino=kasino
            room=kamar,ruangan; bedroom=kamar tidur; bathroom=kamar mandi; bathing=mandi; kitchen=dapur; sink=wastafel; countertop=meja dapur; cabinetry=lemari; drawer=laci; shelf=rak; couch=sofa; loveseat=sofa; chair=kursi; armrest=kursi; bench=bangku; desk=meja; bunk bed=tempat tidur,kasur; pillow=bantal; cushion=bantal; curtain=gorden; lampshade=lampu; clock=jam; tablecloth=taplak meja; placemat=taplak meja; tile=ubin,keramik; brick=bata; wall=dinding,tembok; roof=atap; stairs=tangga; handrail=pegangan tangga; laundry=cucian; porcelain=porselen
            toy=mainan; doll=boneka; plush=boneka; stuffed toy=boneka; lego=lego; miniature=miniatur; balloon=balon; playground=taman bermain; swing=ayunan; ferris wheel=bianglala; carnival=karnaval; circus=sirkus; clown=badut; mascot=maskot; costume=kostum
            baby=bayi; child=anak; youth=remaja; grandparent=kakek,nenek; person=orang; human=orang; crowd=keramaian,orang banyak; community=orang banyak; team=tim; crew=tim; smile=senyum; laugh=tertawa; selfie=swafoto,selfie; sleep=tidur; sitting=duduk; standing=berdiri; love=cinta; heart=hati
            beard=jenggot; moustache=kumis; hair=rambut; bangs=poni,rambut; hand=tangan; foot=kaki; toe=jari kaki; ear=telinga; nail=kuku; mouth=mulut; lipstick=lipstik; eyelash=bulu mata; skin=kulit; muscle=otot; tattoo=tato
            dress=gaun,baju; gown=gaun; blazer=jas; tuxedo=jas; tie=dasi; outerwear=jaket; jacket=jaket; jersey=kaus olahraga,baju; jeans=celana jeans; denim=jeans; shorts=celana pendek; leggings=celana ketat; shoe=sepatu; sneakers=sepatu; hat=topi; cap=topi; beanie=topi; helmet=helm; scarf=syal; veil=kerudung,cadar; sari=sari; glasses=kacamata; sunglasses=kacamata hitam; goggles=kacamata; swimwear=baju renang; wetsuit=baju selam; pocket=saku; textile=kain; leather=kulit; wool=wol; knitting=rajutan; crochet=rajutan; needlework=sulaman; quilting=jahitan
            bag=tas; handbag=tas; jewellery=perhiasan; necklace=kalung; bracelet=gelang; bangle=gelang; ring=cincin; chain=rantai; umbrella=payung
            bride=pengantin,pernikahan,wedding; groom=pengantin,pernikahan,wedding; marriage=pernikahan,wedding; party=pesta; prom=pesta; event=acara; graduation=wisuda; mortarboard=wisuda,toga; christmas=natal; santa claus=sinterklas,natal; presentation=presentasi; competition=lomba; vacation=liburan
            concert=konser; musical instrument=alat musik; musician=musisi; singer=penyanyi; song=musik; pop music=musik; musical=musik; deejay=dj; piano=piano; dance=tari,menari; ballroom=menari
            sports=olahraga; soccer=sepak bola; rugby=rugby; softball=softball; badminton=bulu tangkis; polo=polo; pitch=lapangan; boxer=tinju; archery=panahan; gymnastics=senam; running=lari; marathon=lari,maraton; swimming=renang; surfing=selancar; surfboard=papan selancar; windsurfing=selancar; waterskiing=ski air; snorkeling=snorkeling,menyelam; scuba diving=menyelam; fishing=memancing; skateboard=skateboard; skateboarder=skateboard; longboard=skateboard; skiing=ski,salju; snowboarding=salju; sled=salju; sledding=salju; backpacking=mendaki,hiking; camping=berkemah,kemah
            computer=komputer,laptop; mobile phone=ponsel,hp; television=televisi,tv; subwoofer=speaker; neon=lampu neon
            paper=kertas,dokumen,document; receipt=struk,nota; passport=paspor; newspaper=koran; news=berita; comics=komik; poster=poster; whiteboard=papan tulis; blackboard=papan tulis; money=uang; web page=halaman web; pattern=pola,motif; watercolor paint=lukisan,cat air; statue=patung; flag=bendera; soldier=tentara; army=tentara; metal=logam; monochrome=hitam putih; steaming=uap; superhero=pahlawan super; dragon=naga
        """.split(';', '\n').map { it.trim() }.filter { '=' in it }
            .associate { entry -> entry.substringBefore('=') to entry.substringAfter('=').split(',') }
    }
}
