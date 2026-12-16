import { ref } from 'vue'

const DICT = {
  en: {
    'nav.all': 'All', 'nav.cities': 'Cities', 'nav.signin': 'Sign in', 'nav.orders': 'My orders',
    'nav.wallet': 'Top up wallet', 'nav.signout': 'Sign out', 'nav.language': 'Language',
    'nav.dashboard': 'Dashboard', 'nav.admin': 'Admin',
    'cat.sports': 'Sports', 'cat.music': 'Music', 'cat.shows': 'Shows',
    'genre.football': 'Football', 'genre.basketball': 'Basketball', 'genre.tennis': 'Tennis',
    'genre.motorsport': 'Motorsport', 'genre.esports': 'Esports', 'genre.pop': 'Pop', 'genre.rock': 'Rock',
    'genre.hiphop': 'Hip-hop', 'genre.electronic': 'Electronic', 'genre.classical': 'Classical',
    'genre.jazz': 'Jazz', 'genre.comedy': 'Comedy', 'genre.musical': 'Musicals', 'genre.theatre': 'Theatre',
    'genre.dance': 'Dance', 'genre.magic': 'Magic', 'genre.circus': 'Circus',
    'city.shanghai': 'Shanghai', 'city.beijing': 'Beijing', 'city.shenzhen': 'Shenzhen',
    'city.guangzhou': 'Guangzhou', 'city.chengdu': 'Chengdu', 'city.hangzhou': 'Hangzhou'
  },
  zh: {
    'nav.all': '全部', 'nav.cities': '城市', 'nav.signin': '登录', 'nav.orders': '我的订单',
    'nav.wallet': '钱包充值', 'nav.signout': '退出登录', 'nav.language': '语言',
    'nav.dashboard': '个人中心', 'nav.admin': '管理后台',
    'cat.sports': '体育', 'cat.music': '音乐', 'cat.shows': '演出',
    'genre.football': '足球', 'genre.basketball': '篮球', 'genre.tennis': '网球',
    'genre.motorsport': '赛车', 'genre.esports': '电竞', 'genre.pop': '流行', 'genre.rock': '摇滚',
    'genre.hiphop': '嘻哈', 'genre.electronic': '电子', 'genre.classical': '古典',
    'genre.jazz': '爵士', 'genre.comedy': '喜剧', 'genre.musical': '音乐剧', 'genre.theatre': '话剧',
    'genre.dance': '舞蹈', 'genre.magic': '魔术', 'genre.circus': '马戏',
    'city.shanghai': '上海', 'city.beijing': '北京', 'city.shenzhen': '深圳',
    'city.guangzhou': '广州', 'city.chengdu': '成都', 'city.hangzhou': '杭州'
  }
}

let saved = 'en'
try { saved = localStorage.getItem('lang') || 'en' } catch {}
export const locale = ref(saved)

export function setLocale(l) {
  locale.value = l
  try { localStorage.setItem('lang', l) } catch {}
  document.documentElement.lang = l === 'zh' ? 'zh-CN' : 'en'
}

// reads locale.value, so every template that calls t() re-renders when the language changes
export function t(key) { return DICT[locale.value]?.[key] ?? DICT.en[key] ?? key }