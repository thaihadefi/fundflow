import { currencies, type Currency } from './api/types';

/** What to show in front of an input. */
export const symbols: Record<Currency, string> = { USD: '$', EUR: '€', GBP: '£', SGD: 'SGD', VND: '₫' };

/** One formatter per currency, made once because creating them is slow. */
function formatters(options: (currency: Currency) => Intl.NumberFormatOptions) {
  return Object.fromEntries(currencies.map((currency) =>
    [currency, new Intl.NumberFormat('en-US', { style: 'currency', currency, minimumFractionDigits: 0, ...options(currency) })],
  )) as Record<Currency, Intl.NumberFormat>;
}

const full = formatters((currency) => ({ maximumFractionDigits: currency === 'VND' ? 0 : 2 }));
const compact = formatters(() => ({ notation: 'compact', maximumFractionDigits: 3 })); // also for VND: 1.25B is not 1B
const countries = new Intl.DisplayNames('en', { type: 'region' });
const dateTime = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });

export const money = (amount: number, currency: Currency) => full[currency].format(amount);
/** 80000000 -> $80M */
export const shortMoney = (amount: number, currency: Currency) => compact[currency].format(amount);
/** The ISO country codes, the same list the server accepts. */
const COUNTRY_CODES = (
  'AD AE AF AG AI AL AM AO AQ AR AS AT AU AW AX AZ BA BB BD BE BF BG BH BI BJ BL BM BN BO BQ BR BS BT BV BW BY BZ ' +
  'CA CC CD CF CG CH CI CK CL CM CN CO CR CU CV CW CX CY CZ DE DJ DK DM DO DZ EC EE EG EH ER ES ET FI FJ FK FM FO ' +
  'FR GA GB GD GE GF GG GH GI GL GM GN GP GQ GR GS GT GU GW GY HK HM HN HR HT HU ID IE IL IM IN IO IQ IR IS IT JE ' +
  'JM JO JP KE KG KH KI KM KN KP KR KW KY KZ LA LB LC LI LK LR LS LT LU LV LY MA MC MD ME MF MG MH MK ML MM MN MO ' +
  'MP MQ MR MS MT MU MV MW MX MY MZ NA NC NE NF NG NI NL NO NP NR NU NZ OM PA PE PF PG PH PK PL PM PN PR PS PT PW ' +
  'PY QA RE RO RS RU RW SA SB SC SD SE SG SH SI SJ SK SL SM SN SO SR SS ST SV SX SY SZ TC TD TF TG TH TJ TK TL TM ' +
  'TN TO TR TT TV TW TZ UA UG UM US UY UZ VA VC VE VG VI VN VU WF WS YE YT ZA ZM ZW'
).split(' ');

/** VN -> Vietnam */
export const country = (code: string) => countries.of(code) ?? code;
export const allCountries = COUNTRY_CODES.map((code) => ({ code, name: country(code) })).sort((a, b) => a.name.localeCompare(b.name));
export const when = (iso: string) => dateTime.format(new Date(iso));

/** 1536000 -> 1.5 MB */
export const fileSize = (bytes: number) => bytes < 1e6 ? `${Math.ceil(bytes / 1000)} KB` : `${(bytes / 1e6).toFixed(1)} MB`;

/** COMPLIANCE_APPROVED -> Compliance approved */
export function words(code: string): string {
  const text = code.toLowerCase().replaceAll('_', ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
