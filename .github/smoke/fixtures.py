"""Writes made-up data that uses every Palladium format the converter emits, so CI can load it on a real server.

Nothing here comes from the addon: the values are placeholders. Only run this on a throwaway checkout,
because it writes into src/main/resources.
"""
import json
from pathlib import Path

ROOT = Path('src/main/resources')


def write(path, data):
    target = ROOT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(data, indent=2))


# The mod reads these at start-up.
for name, empty in (('attachment_defaults', {}), ('codex', {}), ('items', []), ('particles', []),
                    ('sounds', []), ('tabs', [])):
    write(f'alienevo_generated/{name}.json', empty)

REF = 'base'
command = {'type': 'palladium:command_result', 'command': ['say hi'], 'operator': '=', 'compare_to': 0, 'log': False}
reference = lambda kind: {'type': f'palladium:{kind}', 'ability': REF}
ranged = lambda kind, **more: {'type': f'palladium:{kind}', 'min': 1, 'max': 2, **more}

conditions = [
    *(reference(k) for k in ('ability_enabled', 'ability_unlocked', 'ability_on_cooldown', 'ability_first_tick')),
    {'type': 'palladium:ability_enabled', 'ability': 'alienevo:fixture#base'},
    ranged('ability_animation_timer_value', ability=REF), ranged('ability_ticks', ability=REF),
    ranged('objective_score', objective='Example.Score'), ranged('health'),
    ranged('energy_bar', energy_bar='energy'),
    {'type': 'palladium:entity_type', 'entity_types': 'minecraft:pig'},
    {'type': 'palladium:entity_type', 'entity_types': ['minecraft:pig', '#minecraft:skeletons']},
    {'type': 'palladium:has_power', 'powers': 'alienevo:fixture'},
    {'type': 'palladium:has_tag', 'tag': 'Example.Tag'},
    {'type': 'palladium:empty_slot', 'slot': 'mainhand'},
    {'type': 'palladium:pose', 'pose': 'crouching'},
    command,
    *({'type': f'palladium:{k}'} for k in ('crouching', 'flying', 'has_movement_input', 'in_rain', 'in_water',
                                           'moving', 'on_ground', 'sprinting', 'under_water')),
    {'type': 'palladium:not', 'conditions': [{'type': 'palladium:sprinting'}]},
    {'type': 'palladium:or', 'conditions': [{'type': 'palladium:sprinting'}]},
    {'type': 'palladium:and', 'conditions': [{'type': 'palladium:sprinting'}]},
    {'type': 'afomni:is_mainhand', 'hand_type': 'x'},
    {'type': 'alienevo:color', 'value': 'x'},
    {'type': 'alienevo:current_alien_nickname', 'value': 'x'},
    {'type': 'alienevo:interval', 'active_ticks': 1, 'disabled_ticks': 1},
    {'type': 'alienevo:is_alien'},
    {'type': 'alienevo:is_crafted', 'craft_type': 'x'},
    {'type': 'alienevo:quick_change_wheel'},
    *({'type': f'alienevo:{k}', 'data_name': 'x'} for k in ('on_wall', 'wall_move', 'wall_run_down', 'wall_run_up')),
]

custom = """afomni:aoe_damage afomni:vax_leap apply_dna_from_prototype_core astro_chargepunch astro_laser_damage
astro_punch_air_damage astro_punch_damage astrojump back_attack_reduction block_particle_feet block_placer block_wave
bounce charge_leap check_code chromastone_tick couple craft_blueprint create_all_dna_prototype_core crystal_pillar
custom_projectile cycle_position decouple decrease_digit display_code elytra_flight entity_damage entity_vacuum
explosion fire_beam fire_immunity fire_particle_bridge freeze_immunity generate_random glow_color_module goo_fire
increase_digit infinity invulnerable line_block_wave line_bridge motion motion_dash motion_roll motion_to_entity
motion_water nickname omni_properties omnitrix_cycle_next omnitrix_cycle_next_animated omnitrix_cycle_playlists
omnitrix_cycle_previous omnitrix_cycle_sounds omnitrix_detransform omnitrix_timer omnitrix_transform
omnitrix_transform_slot particle_ring primary_color_module pyro_surf recharge retrieve_armor roll_damage roll_leap
roll_sound screenshake secondary_color_module slower_hunger sonic_clap spike_dome stat_ability store_armor wall_climb
wall_run""".split()

run = [{'type': 'palladium:run_command', 'command': ['say hi']}]
abilities = {
    'base': {'type': 'palladium:dummy', 'properties': {
        'title': {'translate': 'x'}, 'icon': 'alienevo:textures/gui/empty.png', 'description': 'x',
        'color': 'light_gray', 'hidden_in_gui': True, 'hidden_in_bar': True, 'list_index': -1,
        'animation_timer': {'max': 20}}},
    'timer.short': {'type': 'palladium:dummy', 'properties': {'animation_timer': 5, 'icon': '#alienevo:x'}},
    'timer.loop': {'type': 'palladium:dummy', 'properties': {'animation_timer': {'max': 5, 'behaviour': 'loop'},
                                                            'icon': 'minecraft:glass_pane', 'title': 'x'}},
    'command': {'type': 'palladium:command', 'commands': ['say a'], 'first_tick_commands': ['say b'],
                'last_tick_commands': ['say c']},
    'size': {'type': 'palladium:size', 'size': 8.7, 'size_change_type': 'palladium:default'},
    'phase': {'type': 'palladium:intangibility', 'vertical': True, 'whitelist': '#afomni:phase',
              'blacklist': '#palladium:prevents_intangibility'},
    'overlay': {'type': 'palladium:gui_overlay', 'alignment': 'bottom_center', 'texture': '#alienevo:x',
                'texture_width': 16, 'texture_height': 16, 'translate': [0, -35]},
    **{f'projectile_{arm}': {'type': 'palladium:projectile', 'entity_type': 'palladium:custom_projectile',
                             'entity_data': {'damage': 1, 'lifetime': 20, 'appearances': [],
                                             'entity_hit_actions': run, 'block_hit_actions': run},
                             'velocity': 1, 'inaccuracy': 0, 'swinging_arm': arm, 'ignore_player_movement': True}
       for arm in ('none', 'main_arm')},
    'beam': {'type': 'palladium:beam', 'beam_renderer': 'alienevo:x', 'damage': 1, 'damage_type': 'minecraft:magic',
             'max_distance': 10, 'cause_fire': True, 'smelt_blocks': False, 'set_on_fire_ticks': 20,
             'entity_hit_actions': run, 'block_hit_actions': run},
    'attribute': {'type': 'palladium:attribute_modifier', 'modifiers': [
        {'attribute': 'minecraft:gravity', 'id': 'alienevo:fixture/a', 'amount': 0.1, 'operation': 'add_value'}]},
    'immunity': {'type': 'palladium:damage_immunity',
                 'damage_types': ['#minecraft:is_fall', '#alienevo:evoastra', 'minecraft:drown']},
    'immunity_one': {'type': 'palladium:damage_immunity', 'damage_types': '#minecraft:is_fire'},
    'wheel': {'type': 'palladium:ability_wheel', 'abilities': ['base', 'size']},
    'aim': {'type': 'palladium:aim', 'arm': 'main_arm', 'properties': {'animation_timer': 5}},
    'glow': {'type': 'palladium:entity_glow', 'color': 'red', 'distance': 16, 'mode': 'self'},
    'fire': {'type': 'palladium:fire_aspect', 'time': 40, 'should_stack_time': False, 'max_time': 200},
    'flight': {'type': 'palladium:flight', 'speed_multiplier': 2},
    'levitate': {'type': 'palladium:flight', 'speed_multiplier': 1, 'flight_type': 'palladium:levitation'},
    'water': {'type': 'palladium:fluid_walking'},
    'healing': {'type': 'palladium:healing', 'interval': 20, 'amount': 1},
    'hide': {'type': 'palladium:hide_model_part', 'affects_first_person': True,
             'hidden_model_parts': ['head', 'hat', 'body', 'jacket', 'right_arm', 'right_sleeve', 'left_arm',
                                    'left_sleeve', 'right_leg', 'right_pants', 'left_leg', 'left_pants', 'cape']},
    'invisible': {'type': 'palladium:invisibility'},
    'name': {'type': 'palladium:name_change', 'name': {'text': 'x'}},
    'particles': {'type': 'palladium:particles', 'emitter': 'alienevo:x', 'particle_type': 'minecraft:flame'},
    'sound': {'type': 'palladium:play_sound', 'sound': 'minecraft:entity.pig.ambient', 'volume': 1, 'pitch': 1,
              'looping': False, 'play_self': False},
    'slots': {'type': 'palladium:restrict_slots', 'slots': ['head', 'chest', 'legs', 'feet', 'offhand', 'curios:hands']},
    'shader': {'type': 'palladium:shader_effect', 'shader': 'minecraft:invert'},
    'arms': {'type': 'palladium:show_both_arms'},
    'skin': {'type': 'palladium:skin_change', 'texture': 'alienevo:textures/x.png'},
    'animation': {'type': 'geckolib:trigger_layer_animation', 'render_layer': 'alienevo:x', 'controller': 'x',
                  'trigger': 'x'},
    'energy': {'type': 'palladium:dummy', 'energy_bar_usage': {'energy_bar': 'energy', 'amount': 1}},
    'icon_item': {'type': 'palladium:dummy', 'properties': {'icon': {'type': 'palladium:item', 'item': 'minecraft:glass_pane'}}},
    'icon_texture': {'type': 'palladium:dummy',
                     'properties': {'icon': {'type': 'palladium:texture', 'texture': '#alienevo:x'}}},
    'particle_list': {'type': 'palladium:particles', 'emitter': ['alienevo:x', 'alienevo:y'],
                      'particle_type': 'minecraft:snowflake'},
}
for name in custom:
    abilities['c/' + name.replace(':', '/')] = {'type': name if ':' in name else f'alienevo:{name}'}

# Every condition, both as a list on 'enabling' and on 'unlocking'.
abilities['conditions'] = {'type': 'palladium:dummy', 'state': {'enabling': conditions, 'unlocking': conditions}}

keys = [{'type': 'palladium:ability_key'}, {'type': 'palladium:jump'}, {'type': 'palladium:ability_wheel'},
        *({'type': 'palladium:mouse_click', 'click_type': c} for c in ('left_click', 'right_click', 'middle_click')),
        *({'type': 'palladium:mouse_scroll', 'direction': d, 'cancel_scroll': True} for d in ('up', 'down'))]
for index, key in enumerate(keys):
    handler = {'type': 'palladium:key_bind', 'key_bind': key, 'conditions': [command]}
    if key['type'] != 'palladium:ability_wheel':
        handler.update(behaviour=('activation', 'toggle', 'held')[index % 3], cooldown=20)
    abilities[f'key_{index}'] = {'type': 'palladium:dummy', 'state': {'enabling': handler}}
abilities['timed'] = {'type': 'palladium:dummy', 'state': {'enabling': {
    'type': 'palladium:key_bind', 'behaviour': 'activation', 'time': 20, 'key_bind': {'type': 'palladium:ability_key'}}}}

for name, cost in (('buy_score', {'type': 'palladium:score', 'objective': 'x', 'amount': 1,
                                  'icon': 'alienevo:textures/gui/empty.png', 'description': {'text': 'x'}}),
                   ('buy_level', {'type': 'palladium:experience_level', 'xp_level': 1})):
    abilities[name] = {'type': 'palladium:dummy', 'state': {'unlocking': {
        'type': 'palladium:buyable', 'cost': cost, 'conditions': [reference('ability_unlocked')]}}}

write('data/alienevo/palladium/power/fixture.json', {
    'name': {'text': 'Fixture'}, 'icon': 'alienevo:textures/gui/empty.png', 'persistent_data': True, 'hidden': True,
    'abilities': abilities,
    'energy_bars': {'energy': {'max': 100, 'color': '#cbcbcb', 'auto_increase_per_tick': 1, 'auto_increase_interval': 1},
                    'synced': {'max': 100, 'color': '#D646D6', 'synced_value': {
                        'type': 'palladium:integer_data_attachment', 'attachment': 'alienevo:x', 'fallback': 0}}},
})

write('addon/alienevo/data_attachment/x.json',
      {'type': 'palladium:integer', 'sync_with': 'all', 'copy_on_death': True, 'default': 0})

write('data/alienevo/tracked_scores.json', {'objectives': ['Example.Score']})

# Tag entries that may be absent must not stop the world from loading.
write('data/alienevo/tags/damage_type/evoastra.json', {'values': [{'id': 'ad_astra:oxygen', 'required': False}]})
write('data/alienevo/tags/block/climb.json', {'values': [{'id': '#minecraft:tall_flowers', 'required': False},
                                                        'minecraft:stone']})
write('data/minecraft/tags/point_of_interest_type/acquirable_job_site.json',
      {'values': [{'id': 'alienevo:workbench', 'required': False}]})
write('data/afomni/tags/block/phase.json', {'values': ['minecraft:ice']})

# Temporary negative control: the server must reject this.
write('data/alienevo/palladium/power/broken.json', {
    'name': {'text': 'Broken'}, 'icon': 'alienevo:textures/gui/empty.png',
    'abilities': {'size': {'type': 'palladium:size', 'size': 2}}})
