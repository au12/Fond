#!/usr/bin/env python3
"""Builds "Save to Fond.shortcut", the Shortcut every Fond shares.

It holds no address and no key. When someone adds it, the Shortcuts app asks one question, "Paste your
save link from Fond", and the answer (https://your-fond/api/save/fs_…) is all it needs. From Safari's
share sheet it then:

  1. takes the first link it was given,
  2. loads that page on the phone (which gets past sites that turn servers away),
  3. posts the link and the page to the save link,
  4. shows Fond's answer as a notification: "Saved “Butter Chicken” to Fond."

Apple only imports signed Shortcuts, and signing needs a Mac signed in to iCloud. See README.md.
Run:  python3 shortcut/build.py   (writes shortcut/Save to Fond.shortcut)
"""
import os
import plistlib
import uuid

HERE = os.path.dirname(os.path.abspath(__file__))
OBJ = "￼"


def uid():
    return str(uuid.uuid4()).upper()


def output(u, name):
    return {"Type": "ActionOutput", "OutputUUID": u, "OutputName": name}


def attachment(value):
    return {"Value": value, "WFSerializationType": "WFTextTokenAttachment"}


def text(s="", *refs):
    """A text field. Each ￼ in s is replaced, in order, by one of refs."""
    if not refs:
        return {"Value": {"string": s}, "WFSerializationType": "WFTextTokenString"}
    by_range, at = {}, 0
    for ref in refs:
        at = s.index(OBJ, at)
        by_range[f"{{{at}, 1}}"] = ref
        at += 1
    return {"Value": {"string": s, "attachmentsByRange": by_range}, "WFSerializationType": "WFTextTokenString"}


def action(ident, **params):
    return {"WFWorkflowActionIdentifier": ident, "WFWorkflowActionParameters": params}


link_text, urls, first, page, posted, message = (uid() for _ in range(6))

actions = [
    # 0. The save link, filled in by the import question.
    action("is.workflow.actions.gettext", UUID=link_text, WFTextActionText="", CustomOutputName="Save link"),
    # 1–2. The page that was shared: Safari hands over a web page, other apps a link.
    action("is.workflow.actions.detect.link", UUID=urls, WFInput=attachment({"Type": "ExtensionInput"})),
    action("is.workflow.actions.getitemfromlist", UUID=first, WFItemSpecifier="First Item",
           WFInput=attachment(output(urls, "URLs")), CustomOutputName="Recipe link"),
    # 3. Load it on the phone.
    action("is.workflow.actions.downloadurl", UUID=page, WFURL=text(OBJ, output(first, "Recipe link")),
           WFHTTPMethod="GET", ShowHeaders=False, CustomOutputName="Page"),
    # 4. Send both to Fond.
    action("is.workflow.actions.downloadurl", UUID=posted, WFURL=text(OBJ, output(link_text, "Save link")),
           WFHTTPMethod="POST", WFHTTPBodyType="JSON", ShowHeaders=False,
           WFJSONValues={"Value": {"WFDictionaryFieldValueItems": [
               {"WFItemType": 0, "WFKey": text("url"), "WFValue": text(OBJ, output(first, "Recipe link"))},
               {"WFItemType": 0, "WFKey": text("html"), "WFValue": text(OBJ, output(page, "Page"))},
           ]}, "WFSerializationType": "WFDictionaryFieldValue"},
           CustomOutputName="Fond"),
    # 5–6. Say what happened.
    action("is.workflow.actions.getvalueforkey", UUID=message, WFDictionaryKey="message", WFGetDictionaryValueType="Value",
           WFInput=attachment(output(posted, "Fond")), CustomOutputName="Message"),
    action("is.workflow.actions.notification", WFNotificationActionTitle="Fond",
           WFNotificationActionBody=text(OBJ, output(message, "Message")), WFNotificationActionSound=True),
]

workflow = {
    "WFWorkflowClientVersion": "2607.0.2",
    "WFWorkflowMinimumClientVersion": 900,
    "WFWorkflowMinimumClientVersionString": "900",
    "WFWorkflowIcon": {"WFWorkflowIconStartColor": 1440408063, "WFWorkflowIconGlyphNumber": 61440},
    "WFWorkflowTypes": ["ActionExtension"],
    "WFWorkflowInputContentItemClasses": ["WFURLContentItem", "WFSafariWebPageContentItem"],
    "WFWorkflowOutputContentItemClasses": [],
    "WFWorkflowHasShortcutInputVariables": True,
    "WFWorkflowHasOutputFallback": False,
    "WFQuickActionSurfaces": [],
    "WFWorkflowImportQuestions": [{
        "ActionIndex": 0,
        "Category": "Parameter",
        "ParameterKey": "WFTextActionText",
        "Text": "Paste your save link from Fond (Settings → Save from your phone).",
        "DefaultValue": "",
    }],
    "WFWorkflowActions": actions,
}

out = os.path.join(HERE, "Save to Fond.shortcut")
with open(out, "wb") as f:
    plistlib.dump(workflow, f, fmt=plistlib.FMT_BINARY)
print("wrote", out)
