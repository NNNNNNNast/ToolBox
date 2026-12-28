import WordCount from './WordCount.vue'
import TextDedupe from './TextDedupe.vue'
import CaseConvert from './CaseConvert.vue'
import Base64Tool from './Base64Tool.vue'
import UrlEncode from './UrlEncode.vue'
import Sha256Tool from './Sha256Tool.vue'
import ImageCompress from './ImageCompress.vue'
import ImageFormat from './ImageFormat.vue'
import JsonFormat from './JsonFormat.vue'
import TimestampTool from './TimestampTool.vue'
import RegexTest from './RegexTest.vue'
import UnitConvert from './UnitConvert.vue'
import RadixConvert from './RadixConvert.vue'
import BmiTool from './BmiTool.vue'
import DateCalc from './DateCalc.vue'

import UuidTool from './UuidTool.vue'
import PasswordGen from './PasswordGen.vue'
import TextReverse from './TextReverse.vue'
import LineFilter from './LineFilter.vue'
import JsonToCsv from './JsonToCsv.vue'
import HtmlEntity from './HtmlEntity.vue'
import ColorConvert from './ColorConvert.vue'
import HashTool from './HashTool.vue'
import TextDiff from './TextDiff.vue'
import ImageToBase64 from './ImageToBase64.vue'
import PipelineTool from './PipelineTool.vue'

import AesTool from './AesTool.vue'
import JwtDecode from './JwtDecode.vue'
import MorseCode from './MorseCode.vue'
import HttpStatus from './HttpStatus.vue'
import CronExplain from './CronExplain.vue'
import UserAgentParse from './UserAgentParse.vue'
import MortgageCalc from './MortgageCalc.vue'
import TaxCalc from './TaxCalc.vue'
import RandomPick from './RandomPick.vue'
import Pomodoro from './Pomodoro.vue'

export const toolComponents = {
  'word-count': WordCount,
  'text-dedupe': TextDedupe,
  'case-convert': CaseConvert,
  base64: Base64Tool,
  'url-encode': UrlEncode,
  sha256: Sha256Tool,
  'image-compress': ImageCompress,
  'image-format': ImageFormat,
  'json-format': JsonFormat,
  timestamp: TimestampTool,
  'regex-test': RegexTest,
  'unit-convert': UnitConvert,
  'radix-convert': RadixConvert,
  bmi: BmiTool,
  'date-calc': DateCalc,

  uuid: UuidTool,
  'password-gen': PasswordGen,
  'text-reverse': TextReverse,
  'line-filter': LineFilter,
  'json-to-csv': JsonToCsv,
  'html-entity': HtmlEntity,
  'color-convert': ColorConvert,
  hash: HashTool,
  'text-diff': TextDiff,
  'image-base64': ImageToBase64,
  pipeline: PipelineTool,

  aes: AesTool,
  'jwt-decode': JwtDecode,
  'morse-code': MorseCode,
  'http-status': HttpStatus,
  'cron-explain': CronExplain,
  'ua-parse': UserAgentParse,
  'mortgage-calc': MortgageCalc,
  'tax-calc': TaxCalc,
  'random-pick': RandomPick,
  pomodoro: Pomodoro
}
