// test material for KubeJsTests, not part of the mod
const tagged = entity => entity != null && entity.tags.contains('ucm_check')
const say = text => console.info(`[ucm_check] ${text}`)

UCMEvents.stateStart(event => {
  if (!tagged(event.entity)) return
  say(`stateStart ${event.state} on ${event.entity.type} for ${event.ticks} ticks`)
  if (event.state == 'ucmgametest:script_off') event.cancel()
})
UCMEvents.stateEnd(event => {
  if (tagged(event.entity)) say(`stateEnd ${event.state} expired ${event.expired}`)
})
UCMEvents.effectPlay(event => {
  if (tagged(event.entity)) say(`effectPlay ${event.effect} at ${event.position} speed ${event.values.speed} source ${event.source}`)
  else if (event.entity == null && event.effect == 'ucmgametest:strike') say(`effectPlay ${event.effect} at a place in ${event.level.dimension}`)
})
UCMEvents.effectStart(event => {
  if (tagged(event.entity)) say(`effectStart ${event.effect}`)
})
UCMEvents.effectStop(event => {
  if (tagged(event.entity)) say(`effectStop ${event.effect}`)
})

ServerEvents.basicPublicCommand('ucm_check', event => {
  const entity = event.entity
  UCM.startState(entity, 'ucmgametest:script_off', 2)
  UCM.startState(entity, 'ucmgametest:quit', 1.5)
  UCM.startState(entity, 'ucmgametest:rage', 2)
  UCM.playEffect(entity, 'ucmgametest:strike', {speed: 2}, null)
  UCM.playEffect(event.level, 'ucmgametest:strike', entity.position(), {})
  UCM.startEffect(entity, 'ucmgametest:aura', {})
  say(`playing ${UCM.effectPlaying(entity, 'ucmgametest:aura')} left ${UCM.stateSecondsLeft(entity, 'ucmgametest:rage')} material ${UCM.entityMaterial(entity)} ${UCM.itemMaterial('minecraft:iron_sword')} ${UCM.blockMaterial('minecraft:stone')}`)
  UCM.stopEffect(entity, 'ucmgametest:aura')
  entity.addTag('ucm_done')
})
