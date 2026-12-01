"""Pure shared admission receipts; no input projection or engine state is constructed."""
MAX_LONG = (1 << 63) - 1


def integer(value):
    return isinstance(value, int) and not isinstance(value, bool)


def require(ok, message):
    if not ok: raise ValueError('admission receipt: ' + message)


def hash_selected(seed, chooser, ordinal):
    mask = (1 << 64) - 1
    def mix(value):
        value = ((value ^ (value >> 30)) * 0xbf58476d1ce4e5b9) & mask
        value = ((value ^ (value >> 27)) * 0x94d049bb133111eb) & mask
        return value ^ (value >> 31)
    return (mix(ordinal ^ mix((seed + chooser) & mask)) & 3) == 0


def validate(value, chooser):
    require(isinstance(value, dict) and set(value) == {'schemaVersion', 'policy', 'denominator', 'observationSeed', 'ordinal', 'status'}, 'invalid fields')
    require(integer(value['schemaVersion']) and value['schemaVersion'] == 1, 'unsupported schema')
    status = value['status']
    require(isinstance(status, str) and status in {'ADMITTED', 'SAMPLED_OUT', 'BYPASSED', 'UNESTABLISHED', 'COUNTER_OVERFLOW'}, 'invalid status')
    if status in ('BYPASSED', 'UNESTABLISHED'):
        require(all(value[k] is None for k in ('policy', 'denominator', 'observationSeed', 'ordinal')), 'unissued ticket claims configuration')
        return
    if value['policy'] == 'FIXED_SHARE_PREFIX_V1':
        require(integer(value['denominator']) and value['denominator'] == 1 and value['observationSeed'] is None, 'invalid prefix configuration')
        require(status != 'SAMPLED_OUT', 'prefix ticket cannot be sampled out')
    else:
        require(value['policy'] == 'HASH_THINNED_V1' and integer(value['denominator']) and value['denominator'] == 4, 'unsupported policy')
        require(integer(value['observationSeed']) and 0 <= value['observationSeed'] <= MAX_LONG, 'invalid seed')
        require(integer(chooser) and 0 <= chooser <= MAX_LONG, 'invalid chooser key')
    if status == 'COUNTER_OVERFLOW':
        require(value['ordinal'] is None, 'overflow claims an issued ordinal')
        return
    require(integer(value['ordinal']) and 0 < value['ordinal'] <= MAX_LONG, 'invalid ordinal')
    if value['policy'] == 'HASH_THINNED_V1':
        require((status == 'ADMITTED') == hash_selected(value['observationSeed'], chooser, value['ordinal']), 'status disagrees with native hash')
