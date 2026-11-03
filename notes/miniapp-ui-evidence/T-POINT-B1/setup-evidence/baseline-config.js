module.exports = {
  "baseUrl": "http://172.19.154.252:18981",
  "fakeIdentity": true,
  "fakeMemberAuthorization": true,
  "phoneAuthorizationEnabled": false,
  "simIdentities": [
    "entry-owner",
    "entry-dentist"
  ],
  "memberFixtures": [
    {
      "label": "人工客户甲",
      "loginCode": "entry-a-login",
      "phoneAuthorizationCode": "entry-a-phone",
      "reloginCode": "dev:openid:entry-member-a"
    },
    {
      "label": "联合实测100/60客户",
      "loginCode": "joint-flow-login",
      "phoneAuthorizationCode": "joint-flow-phone",
      "reloginCode": "dev:openid:entry-joint-flow"
    },
    {
      "label": "联合实测姓名新客户",
      "loginCode": "joint-name-login",
      "phoneAuthorizationCode": "joint-name-phone",
      "reloginCode": "dev:openid:entry-joint-name"
    },
    {
      "label": "联合实测多诊所客户",
      "loginCode": "joint-multi-login",
      "phoneAuthorizationCode": "joint-multi-phone",
      "reloginCode": "dev:openid:entry-joint-multi"
    }
  ],
  "storage": {
    "token": "loopbase_joint_baseline_token",
    "simIdentity": "loopbase_joint_baseline_identity"
  }
};
