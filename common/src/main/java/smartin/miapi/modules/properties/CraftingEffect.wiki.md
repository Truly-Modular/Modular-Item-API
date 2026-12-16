@header Crafting Effect Property
@path /data_types/properties/crafting_effect

Crafting Effects work by evaluating the condition during craft.
then the ID is saved to the module data.
if this data is set, the properties are applied.
the properties work the same as in Synergies with merge, replace and remove.


example:
```json
{
    "crafting_effect": {
        "id": "my_addon:custom_effect",
        "condition": {
            "type": "miapi:advancement",
            "advancement": "minecraft:nether/obtain_crying_obsidian"
        },
        "merge": {
            "alpha_overwrite": 0.3
        }
    }
}
```